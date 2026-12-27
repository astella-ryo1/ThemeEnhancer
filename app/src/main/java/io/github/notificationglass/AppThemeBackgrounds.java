package io.github.notificationglass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.NinePatch;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.NinePatchDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class AppThemeBackgrounds {
    private static final String MMS = "com.android.mms";
    private static final String BROWSER = "com.heytap.browser";
    private static final String INCALL = "com.android.incallui";
    private static final String SETTINGS = "com.android.settings";
    private static final String CONTACTS = "com.android.contacts";
    private static final String MMS_COORDINATOR = "coordinator";
    private static final String MMS_APP_BAR = "appBarLayout";
    private static final String MMS_TOOLBAR = "toolbar";
    private static final String MMS_PREFERENCE_LIST = "recycler_view";
    private static final String MMS_COMPOSER_BOTTOM = "conversation_fragment_bottom_container";
    private static final String MMS_COMPOSER = "message_compose_view_container";
    private static final String MMS_EDITOR = "compose_message_edit_layout";
    private static final String CONTACTS_APP_BAR = "appBarLayout";
    private static final String CONTACTS_TOOLBAR = "toolbar";
    private static final String CONTACT_CALL = "layout_call";
    private static final String CONTACT_SMS = "layout_sms";
    private static final String CONTACT_VIDEO = "layout_video";
    private static final String BUSINESS_HALL_TOOLBAR = "tool_bar";
    private static final String CALL_DETAIL = "com.android.contacts.activities.CallDetailActivity";
    private static final String CONTACT_ACTION_CARD = "com.android.contacts.detail.DetailHeaderActionCardView";
    private static final String BUSINESS_HALL_WEB = "com.finshell.businesshall.view.activity.BusinessWebViewActivity";
    private static final String MMS_PREFERENCES = "com.oplus.mms.ui.MessagingPreferenceBasicActivity";
    private static final String MMS_CONVERSATION = "com.android.mms.ui.conversation.ConversationActivity";
    private static final String CALL_LOG_APP_BAR = "appbar";
    private static final Set<String> SCOPES = Set.of(
            SETTINGS, CONTACTS, MMS, INCALL, BROWSER);
    private static final Set<String> SURFACE_COLORS = Set.of(
            "coui_color_background", "coui_color_background_with_card",
            "coui_color_background_elevated", "coui_color_background_elevatedWithCard",
            "coui_color_background_top", "coui_color_card", "coui_color_card_background",
            "coui_color_surface_with_card", "mms_bg_card_receive_normal", "oplus_nav_bar_background");
    private static final Set<String> SURFACE_DRAWABLES = Set.of(
            "coui_window_background", "coui_window_background_selector",
            "coui_window_background_with_card", "coui_window_background_with_card_selector",
            "common_toolbar_bg", "coui_toolbar_bg", "coui_with_card_toolbar_bg",
            "coui_list_toolbar_bg", "coui_list_statusbar_bg", "oplus_toolbar_bg", "toolbar_bg",
            "coui_list_preference_bg", "pb_bg_dialer", "mms_bg_main_page_card",
            "mms_bg_push_message_normal", "mms_bg_card_receive_normal");
    private static final String MMS_NOTICE_CARD = "mms_bg_main_page_card";
    private static final String MMS_PUSH_CARD = "mms_bg_push_message_normal";
    private static final Set<String> WINDOWS = Set.of("coui_window_background",
            "coui_window_background_selector", "coui_window_background_with_card",
            "coui_window_background_with_card_selector");
    private static final String OVERLAY = AppThemeBackgrounds.class.getName() + ".overlay";
    private static final android.graphics.ColorMatrixColorFilter DIALPAD_GLASS_FILTER =
            new android.graphics.ColorMatrixColorFilter(new float[] {
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0.09f, 0f
            });

    private final String packageName;
    private final File archive;
    private final ThreadLocal<Overlay> loadingOverlay = new ThreadLocal<>();
    private long pageArchiveModified = -1;
    private long pageArchiveSize = -1;
    private boolean pageArchiveNight;
    private PageImage pageImage;
    private volatile boolean enabled;
    private volatile boolean initialModuleEnabled;
    private volatile LockWallpaper lockWallpaper;
    private Runnable refreshThemeControls;

    private AppThemeBackgrounds(String packageName) {
        this.packageName = packageName;
        archive = new File("/data/theme", packageName);
    }

    static boolean supports(String packageName) {
        return packageName != null && SCOPES.contains(packageName);
    }

    static void install(String packageName, ClassLoader loader) {
        AppThemeBackgrounds manager = new AppThemeBackgrounds(packageName);
        ThemeColors.install(packageName, () -> manager.lockWallpaper);
        manager.refreshThemeControls = ThemeColors.watchControls(loader, packageName);
        try {
            manager.installWallpaperHooks();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        try {
            manager.installFrameworkHooks();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        if (CONTACTS.equals(packageName) || MMS.equals(packageName)) {
            try {
                manager.installAppBarWallpaper();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (CONTACTS.equals(packageName)) {
            try {
                CardAppearance.installContactDetails(loader, () -> manager.lockWallpaper);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                manager.installContactActionMaterial(loader);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                BusinessHallAppearance.install(() -> manager.lockWallpaper);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (SETTINGS.equals(packageName)) {
            try {
                OtaCardTheme.install(loader);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                SettingsPageBackgrounds.install(loader, () -> manager.lockWallpaper,
                        manager::settingsBackgroundAllowed, manager::dimWallpaper);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                CardAppearance.installAppListDividers(loader,
                        view -> SettingsPageBackgrounds.isTrackedWindow(view) ? manager.lockWallpaper : null);
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                // The drawable still handles dividers attached directly to views.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                CardAppearance.installSettings(loader, () -> manager.lockWallpaper);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (BROWSER.equals(packageName)) {
            try {
                manager.installBrowserCards();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                CardAppearance.installSettings(loader, () -> manager.lockWallpaper);
            } catch (ClassNotFoundException | NoSuchMethodException unavailable) {
                // The COUI card-list hook also covers browser builds without AndroidX preferences.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (MMS.equals(packageName)) {
            try {
                CardAppearance.installMessages(loader, () -> manager.lockWallpaper);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
            try {
                CardAppearance.installSettings(loader, () -> manager.lockWallpaper);
            } catch (ClassNotFoundException | NoSuchMethodException unavailable) {
                // The COUI card-list hook still covers preference card rows.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        if (!INCALL.equals(packageName)) {
            DarkOverlayAppearance.install(loader, manager::darkOverlayPage,
                    view -> true,
                    SETTINGS.equals(packageName), view -> manager.lockWallpaper);
        }
        NativePageBackgrounds.install(loader, packageName, manager::active, manager::pageActive,
                manager::followsAlternate, manager::pageWallpaper, () -> manager.lockWallpaper);
        XposedBridge.log("NotificationGlass: native app theme hooks installed for " + packageName);
    }

    private void installContactActionMaterial(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> card = GlassModule.load(loader, CONTACT_ACTION_CARD);
        Class<?> drawable = GlassModule.load(loader, "com.coui.appcompat.spotlight.COUISpotLightEffectDrawable");
        Class<?> type = GlassModule.load(loader, "com.coui.appcompat.spotlight.COUISpotLightEffect$SpotLightType");
        Method configure = GlassModule.exact(card, "j", drawable);
        Method setType = GlassModule.exact(drawable, "setSpotLightType", Context.class, type);
        Object transparent = type.getField("TYPE_TRANSPARENT_SMALL_2").get(null);
        WeakHashMap<View, Boolean> reported = new WeakHashMap<>();
        GlassModule.addHook(new ArrayList<>(), configure, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                if (!isContactAction(view) || param.args[0] == null || !controlThemeActive()) {
                    return;
                }
                setType.invoke(param.args[0], view.getContext(), transparent);
                param.setResult(null);
                if (reported.put(view, Boolean.TRUE) == null) {
                    XposedBridge.log("NotificationGlass: transparent contact action material "
                            + Integer.toHexString(view.getId()));
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(configure);
        // Also wrap DetailHeaderActionCardView onDraw / dispatchDraw with ThemeColors.layerPaint(accent)
        // when accent is active so any blue tint inside COUISpotLightEffectDrawable or capsule icons
        // (e.g. Call Detail "短信" capsule) shifts cleanly to the theme accent while white icons stay pure white.
        XC_MethodHook tintActionCapsule = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!isContactAction(view) || !controlThemeActive()
                        || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                int accent = ThemeColors.accent(lockWallpaper);
                if (accent < 0) {
                    return;
                }
                Canvas canvas = (Canvas) param.args[0];
                int x = view.getScrollX();
                int y = view.getScrollY();
                param.setObjectExtra("contactActionAccentLayer",
                        canvas.saveLayer(x, y, x + view.getWidth(), y + view.getHeight(),
                                ThemeColors.layerPaint(accent)));
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("contactActionAccentLayer") instanceof Integer saved) {
                    ((Canvas) param.args[0]).restoreToCount(saved);
                }
            }
        };
        try {
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(View.class, "onDraw", Canvas.class),
                    tintActionCapsule);
        } catch (ReflectiveOperationException ignored) {
        }
        try {
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(android.view.ViewGroup.class, "dispatchDraw", Canvas.class),
                    tintActionCapsule);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private void installWallpaperHooks() throws ReflectiveOperationException {
        Method attach = GlassModule.exact(Application.class, "attach", Context.class);
        Class<?> impl = GlassModule.load(Resources.class.getClassLoader(), "android.content.res.ResourcesImpl");
        Method drawable = ScrimCompat.resolveLoadDrawable(impl);
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            GlassModule.addHook(hooks, attach, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Application app = (Application) param.thisObject;
                    if (!param.hasThrowable() && packageName.equals(app.getPackageName())) {
                        lockWallpaper = new LockWallpaper(app, false);
                        lockWallpaper.onAccentChanged(refreshThemeControls);
                    }
                }
            });
            if (drawable != null) {
                GlassModule.addHook(hooks, drawable, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        LockWallpaper wallpaper = lockWallpaper;
                        TypedValue value = (TypedValue) param.args[1];
                        if (wallpaper == null || param.hasThrowable()
                                || !(param.getResult() instanceof Drawable original)) {
                            return;
                        }
                        Resources resources = (Resources) param.args[0];
                        int id = (int) param.args[2];
                        Drawable card = CardAppearance.resource(packageName, resources, id, original, wallpaper);
                        if (card != original) {
                            param.setResult(card);
                            return;
                        }
                        if (value.string == null) {
                            return;
                        }
                        String path = value.string.toString();
                        boolean preferenceList = SETTINGS.equals(packageName)
                                && path.contains("/coui_list_preference_bg.");
                        if (!preferenceList && !path.contains("/coui_window_background")) {
                            return;
                        }
                        try {
                            String name = resources.getResourceEntryName(id);
                            boolean listBackground = preferenceList && "coui_list_preference_bg".equals(name);
                            if ((listBackground || WINDOWS.contains(name))
                                    && packageName.equals(resources.getResourcePackageName(id))) {
                                if (SETTINGS.equals(packageName)) {
                                    param.setResult(wallpaper.wrapSettings(original, () -> dimWallpaper(resources),
                                            () -> settingsBackgroundAllowed(resources)));
                                } else {
                                    boolean themed = original instanceof DimmedSurface
                                            || isBitmapSurface(original.getCurrent());
                                    param.setResult(wallpaper.wrap(original, themed, () -> dimWallpaper(resources)));
                                }
                            }
                        } catch (Resources.NotFoundException unavailable) {
                            // Keep the resolved drawable if it cannot be identified.
                        }
                    }
                });
            }
        } catch (RuntimeException | LinkageError error) {
            hooks.forEach(XC_MethodHook.Unhook::unhook);
            throw error;
        }
    }

    private void installAppBarWallpaper() throws ReflectiveOperationException {
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        Method draw = GlassModule.exact(View.class, "draw", Canvas.class);
        WeakHashMap<View, Boolean> reported = new WeakHashMap<>();
        WeakHashMap<View, PageSurface> pageSurfaces = new WeakHashMap<>();
        int[] position = new int[2];
        if (MMS.equals(packageName)) {
            SettingsPageBackgrounds.hookToolbarButtonBackground(new ArrayList<>(), drawBackground,
                    view -> lockWallpaper);
        }
        GlassModule.addHook(new ArrayList<>(), drawBackground, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                LockWallpaper wallpaper = lockWallpaper;
                View view = (View) param.thisObject;
                if (wallpaper == null) {
                    return;
                }
                if (MMS.equals(packageName) && CardAppearance.isCardListView(view)
                        && CardAppearance.drawCardListBackground(view, (Canvas) param.args[0], wallpaper)) {
                    param.setResult(null);
                    return;
                }
                if (CONTACTS.equals(packageName)
                        && BusinessHallAppearance.drawHomeAppBar((Canvas) param.args[0], view, wallpaper)) {
                    param.setResult(null);
                    return;
                }
                String control = immersiveControl(view);
                if (control != null && controlThemeActive()) {
                    int accent = isContactAction(view) ? ThemeColors.accent(wallpaper) : -1;
                    if (fadeControlBackground(param, view, 128, accent)
                            && reported.put(view, Boolean.TRUE) == null) {
                        XposedBridge.log("NotificationGlass: immersive " + control);
                    }
                    return;
                }
                String page = secondaryPage(view);
                if (page == null && !isHomeAppBar(view)) {
                    return;
                }
                Canvas canvas = (Canvas) param.args[0];
                wallpaper.observeView(view);
                boolean applied = wallpaper.enabled() && wallpaper.drawInWindow(canvas, view,
                        dimWallpaper(view.getResources()));
                if (!applied && page != null && wallpaper.enabled()) {
                    applied = drawPageSurface(canvas, view, position, pageSurfaces);
                }
                if (applied) {
                    param.setResult(null);
                    if (page != null && reported.put(view, Boolean.TRUE) == null) {
                        XposedBridge.log("NotificationGlass: page wallpaper applied to " + page
                                + " (" + view.getClass().getSimpleName() + ")");
                    }
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("backgroundLayer") instanceof Integer saved) {
                    ((Canvas) param.args[0]).restoreToCount(saved);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(draw);
    }

    private static boolean isMessageEditor(View view) {
        if (view.getId() != View.NO_ID) {
            return ResourceIds.matchesId(view, MMS, MMS_EDITOR);
        }
        if (!(view instanceof LinearLayout) || !(view.getParent() instanceof LinearLayout row)
                || !(row.getParent() instanceof View compose)
                || !ResourceIds.matchesId(compose, MMS, "message_compose_view_container")
                || ResourceIds.resolve(view.getResources(), MMS, "id", MMS_EDITOR) != 0) {
            return false;
        }
        View input = ResourceIds.findByName(view, MMS, "compose_message_text");
        return input != null && input.getParent() instanceof View group && group.getParent() == view;
    }

    private String immersiveControl(View view) {
        int id = view.getId();
        if (CONTACTS.equals(packageName) && isContactAction(view)) {
            return "contact detail action " + Integer.toHexString(id);
        }
        if (MMS.equals(packageName) && isMessageEditor(view)
                && MMS_CONVERSATION.equals(activityName(view.getContext()))) {
            return "SMS editor";
        }
        return null;
    }

    private boolean controlThemeActive() {
        LockWallpaper wallpaper = lockWallpaper;
        return wallpaper != null && modificationsEnabled() && (wallpaper.hasAlternate() || archive.canRead());
    }

    private static boolean isContactAction(View view) {
        if (view == null) {
            return false;
        }
        if (CONTACT_ACTION_CARD.equals(view.getClass().getName())) {
            return true;
        }
        if (ResourceIds.matchesId(view, CONTACTS, CONTACT_CALL)
                || ResourceIds.matchesId(view, CONTACTS, CONTACT_SMS)
                || ResourceIds.matchesId(view, CONTACTS, CONTACT_VIDEO)) {
            return true;
        }
        int id = view.getId();
        if (id != View.NO_ID) {
            try {
                String entry = view.getResources().getResourceEntryName(id);
                return "layout_call".equals(entry) || "layout_sms".equals(entry) || "layout_video".equals(entry);
            } catch (RuntimeException ignored) {
            }
        }
        return false;
    }

    private static boolean fadeControlBackground(
            XC_MethodHook.MethodHookParam param, View view, int alpha, int accent) {
        if (view.getBackground() == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return false;
        }
        Canvas canvas = (Canvas) param.args[0];
        int x = view.getScrollX();
        int y = view.getScrollY();
        if (accent >= 0) {
            Paint paint = ThemeColors.layerPaint(accent);
            paint.setAlpha(alpha);
            param.setObjectExtra("backgroundLayer",
                    canvas.saveLayer(x, y, x + view.getWidth(), y + view.getHeight(), paint));
        } else {
            param.setObjectExtra("backgroundLayer",
                    canvas.saveLayerAlpha(x, y, x + view.getWidth(), y + view.getHeight(), alpha));
        }
        return true;
    }

    private String secondaryPage(View view) {
        if (CONTACTS.equals(packageName)) {
            boolean appBar = ResourceIds.matchesId(view, CONTACTS, CONTACTS_APP_BAR);
            boolean toolbar = ResourceIds.matchesId(view, CONTACTS, CONTACTS_TOOLBAR);
            boolean businessHallToolbar = ResourceIds.matchesId(view, CONTACTS, BUSINESS_HALL_TOOLBAR);
            if (appBar || toolbar || businessHallToolbar) {
                String page = activityName(view.getContext());
                return (CALL_DETAIL.equals(page) && !businessHallToolbar)
                        || (BUSINESS_HALL_WEB.equals(page) && !toolbar) ? page : null;
            }
        }
        if (MMS.equals(packageName)) {
            boolean appBar = ResourceIds.matchesId(view, MMS, MMS_APP_BAR);
            boolean toolbar = ResourceIds.matchesId(view, MMS, MMS_TOOLBAR);
            boolean preferenceList = ResourceIds.matchesId(view, MMS, MMS_PREFERENCE_LIST);
            if (appBar || toolbar || preferenceList) {
                String page = activityName(view.getContext());
                return MMS_PREFERENCES.equals(page) || (!preferenceList && MMS_CONVERSATION.equals(page))
                        ? page : null;
            }
        }
        if (MMS.equals(packageName) && (ResourceIds.matchesId(view, MMS, MMS_COMPOSER_BOTTOM)
                || view.getId() == View.NO_ID && view instanceof FrameLayout
                && view.getParent() instanceof View parent && ResourceIds.matchesId(parent, MMS, MMS_COMPOSER_BOTTOM)
                && ResourceIds.findByName(view, MMS, MMS_COMPOSER) != null)) {
            return MMS_CONVERSATION.equals(activityName(view.getContext())) ? MMS_CONVERSATION : null;
        }
        return null;
    }

    static boolean isBusinessWebPage(View web) {
        return BUSINESS_HALL_WEB.equals(activityName(web.getContext()))
                || BUSINESS_HALL_WEB.equals(activityName(web.getRootView().getContext()));
    }

    private static String activityName(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity) {
                return context.getClass().getName();
            }
            Context base = wrapper.getBaseContext();
            if (base == context) {
                break;
            }
            context = base;
        }
        return null;
    }

    private boolean drawPageSurface(Canvas canvas, View view, int[] position,
            WeakHashMap<View, PageSurface> pageSurfaces) {
        View root = view.getRootView();
        if (view.getWidth() <= 0 || view.getHeight() <= 0 || root.getWidth() <= 0 || root.getHeight() <= 0) {
            return false;
        }
        Resources resources = view.getResources();
        boolean night = dark(resources);
        PageSurface surface = pageSurfaces.get(view);
        if (surface == null || surface.night() != night) {
            surface = new PageSurface(night, pageWallpaper(resources, false));
            pageSurfaces.put(view, surface);
        }
        Drawable background = surface.background();
        if (background == null) {
            return false;
        }
        root.getLocationInWindow(position);
        int rootX = position[0];
        int rootY = position[1];
        view.getLocationInWindow(position);
        int left = rootX - position[0] + view.getScrollX();
        int top = rootY - position[1] + view.getScrollY();
        background.setBounds(left, top, left + root.getWidth(), top + root.getHeight());
        int saved = canvas.save();
        try {
            canvas.clipRect(view.getScrollX(), view.getScrollY(), view.getScrollX() + view.getWidth(),
                    view.getScrollY() + view.getHeight());
            background.draw(canvas);
        } finally {
            canvas.restoreToCount(saved);
        }
        return true;
    }

    private boolean isHomeAppBar(View view) {
        if (MMS.equals(packageName)) {
            return ResourceIds.matchesId(view, MMS, MMS_APP_BAR) && view.getParent() instanceof View parent
                    && ResourceIds.matchesId(parent, MMS, MMS_COORDINATOR);
        }
        if (ResourceIds.matchesId(view, CONTACTS, CALL_LOG_APP_BAR)) {
            return "com.android.contacts.framework.baseui.widget.AppBarLayoutView"
                    .equals(view.getClass().getName());
        }
        if (ResourceIds.matchesId(view, CONTACTS, CONTACTS_APP_BAR)) {
            return "com.oplus.contacts.list.widget.ContactsMainListCollapsableAppBarLayout"
                    .equals(view.getClass().getName());
        }
        return false;
    }

    private void installFrameworkHooks() throws ReflectiveOperationException {
        ClassLoader framework = Resources.class.getClassLoader();
        Class<?> impl = GlassModule.load(framework, "android.content.res.ResourcesImpl");
        Class<?> ext = GlassModule.load(framework, "android.content.res.ResourcesImplExt");
        Class<?> extInterface = GlassModule.load(framework, "android.content.res.IResourcesImplExt");
        Class<?> baseFile = GlassModule.load(framework, "android.content.res.OplusBaseFile");
        Class<?> themeResources = GlassModule.load(framework, "android.content.res.OplusThemeResources");
        Class<?> zip = GlassModule.load(framework, "android.content.res.OplusThemeZipFile");
        Class<?> multiZip = GlassModule.load(framework, "android.content.res.OplusThemeZipFile$MultiZipFile");

        Method attach = GlassModule.exact(Application.class, "attach", Context.class);
        Method getImpl = GlassModule.exact(Resources.class, "getImpl");
        Field resourceExt = GlassModule.field(impl, "mResourcesImplExt");
        Method clearCaches = GlassModule.exact(impl, "clearAllCaches");
        Method getResourceName = GlassModule.exact(impl, "getResourceName", int.class);
        Method getImplFromExt = GlassModule.exact(ext, "getResourcesImpl");
        Method getConfiguration = GlassModule.exact(ext, "getConfiguration");
        Method update = GlassModule.exact(ext, "checkUpdate", int.class, boolean.class);
        Method checkTheme = GlassModule.exact(themeResources, "checkUpdate");
        Method reject = GlassModule.exact(baseFile, "rejectTheme", extInterface, String.class);
        Method loadOverlay = GlassModule.exact(ext, "loadOverlayDrawable",
                Resources.class, TypedValue.class, int.class);
        Method themeInt = GlassModule.exact(ext, "getThemeInt", int.class, int.class, int.class);
        Method zipEntry = GlassModule.exact(zip, "getZipInputStream",
                String.class, multiZip, boolean.class);

        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            GlassModule.addHook(hooks, reject, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && Boolean.TRUE.equals(param.getResult())
                            && packageName.equals(param.args[1]) && hasTheme()) {
                        param.setResult(false);
                    }
                }
            });
            GlassModule.addHook(hooks, attach, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Context context = (Context) param.args[0];
                    if (!packageName.equals(context.getPackageName())) {
                        return;
                    }
                    enabled = Boolean.TRUE.equals(ThemePreferences.read(context));
                    initialModuleEnabled = ThemePreferences.modificationsEnabled(context);
                    if (!hasTheme() || !ThemeBackgrounds.systemNight(context.getResources())) {
                        return;
                    }
                    // The app's base Resources may have been created before Application.attach.
                    try {
                        Object resources = getImpl.invoke(context.getResources());
                        Object extension = resourceExt.get(resources);
                        if (ext.isInstance(extension)) {
                            clearCaches.invoke(resources);
                            update.invoke(extension, ActivityInfo.CONFIG_UI_MODE, false);
                        } else {
                            enabled = false;
                        }
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                        enabled = false;
                        XposedBridge.log(unavailable);
                    }
                }
            });
            GlassModule.addHook(hooks, themeInt,
                    colorHook(getConfiguration, getImplFromExt, getResourceName));
            GlassModule.addHook(hooks, loadOverlay, overlayHook());
            GlassModule.addHook(hooks, zipEntry, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Overlay overlay = loadingOverlay.get();
                    if (overlay != null && overlay.surface
                            && !param.hasThrowable() && param.getResult() != null) {
                        String path = (String) param.args[0];
                        int slash = path.lastIndexOf('/');
                        overlay.fromZip = true;
                        overlay.nightAsset = slash >= 0
                                && path.substring(0, slash).contains("-night");
                    }
                }
            });
            GlassModule.deoptimizeIfAvailable(checkTheme);
        } catch (RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                hook.unhook();
            }
            throw error;
        }
    }

    private void installBrowserCards() throws ReflectiveOperationException {
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        GlassModule.addHook(new ArrayList<>(), drawBackground, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (CardAppearance.isCardListView(view)
                        && CardAppearance.drawCardListBackground(view, (Canvas) param.args[0], lockWallpaper)) {
                    param.setResult(null);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
    }

    private XC_MethodHook colorHook(Method getConfiguration, Method getImpl, Method getResourceName) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !(param.getResult() instanceof Integer color)
                        || (color >>> 24) != 0xff || !enabled || !modificationsEnabled()
                        || !ThemeBackgrounds.systemNight(Resources.getSystem())) {
                    return;
                }
                try {
                    if (!BROWSER.equals(packageName)
                            && (!(getConfiguration.invoke(param.thisObject) instanceof Configuration config)
                                || !config.isNightModeActive())) {
                        return;
                    }
                    Object resources = getImpl.invoke(param.thisObject);
                    String name = (String) getResourceName.invoke(resources, param.args[0]);
                    String prefix = packageName + ":color/";
                    if (name.startsWith(prefix) && SURFACE_COLORS.contains(name.substring(prefix.length()))) {
                        param.setResult(dimColor(color));
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                    // Keep the native value when its resource cannot be identified.
                }
            }
        };
    }

    private XC_MethodHook overlayHook() {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!enabled || !modificationsEnabled()) {
                    return;
                }
                Overlay parent = loadingOverlay.get();
                Resources resources = (Resources) param.args[0];
                String name = null;
                int id = (int) param.args[2];
                try {
                    if (packageName.equals(resources.getResourcePackageName(id))) {
                        name = resources.getResourceEntryName(id);
                    }
                } catch (Resources.NotFoundException unavailable) {
                    // This resource belongs to another lookup context.
                }
                boolean surface = name != null && dark(resources) && SURFACE_DRAWABLES.contains(name);
                boolean dialpadBg = CONTACTS.equals(packageName) && name != null && name.startsWith("pb_bg_dialer");
                if (surface || dialpadBg || parent != null) {
                    boolean noticeCard = MMS.equals(packageName) && MMS_NOTICE_CARD.equals(name);
                    Overlay overlay = new Overlay(parent, surface, noticeCard, dialpadBg);
                    param.setObjectExtra(OVERLAY, overlay);
                    loadingOverlay.set(overlay);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.getObjectExtra(OVERLAY) instanceof Overlay current)) {
                    return;
                }
                if (current.parent == null) {
                    loadingOverlay.remove();
                } else {
                    loadingOverlay.set(current.parent);
                }
                if (!param.hasThrowable() && current.dialpadBg) {
                    LockWallpaper follow = lockWallpaper;
                    if (follow != null && follow.backgroundMode() == SurfaceOptions.COLOR) {
                        return;
                    }
                    boolean transparentDialpad = follow != null
                            ? (follow.enabled() || follow.hasAlternate()) && follow.cardMode() != SurfaceOptions.COLOR
                            : hasTheme();
                    if (transparentDialpad && param.getResult() instanceof Drawable original) {
                        Drawable glass = original.mutate();
                        glass.setColorFilter(DIALPAD_GLASS_FILTER);
                        param.setResult(glass);
                        return;
                    }
                }
                if (!current.surface || param.hasThrowable()) {
                    return;
                }
                Object drawable = param.getResult();
                if (current.fromZip && isBitmapSurface(drawable)) {
                    if (!current.nightAsset) {
                        Resources resources = (Resources) param.args[0];
                        param.setResult(new DimmedSurface((Drawable) drawable, resources,
                                BROWSER.equals(packageName), AppThemeBackgrounds.this::modificationsEnabled));
                    }
                } else if (drawable == null && current.noticeCard) {
                    Resources resources = (Resources) param.args[0];
                    // The light card XML delegates to this drawable. The dark XML uses a fill.
                    int pushCardId = ResourceIds.resolve(resources, MMS, "drawable", MMS_PUSH_CARD);
                    Drawable card = pushCardId == 0 ? null : themedSurface(resources, pushCardId, MMS_PUSH_CARD);
                    if (card != null) {
                        param.setResult(card);
                    }
                }
            }
        };
    }

    private boolean hasTheme() {
        return enabled && modificationsEnabled() && archive.isFile() && archive.canRead();
    }

    private boolean modificationsEnabled() {
        LockWallpaper wallpaper = lockWallpaper;
        return wallpaper == null ? initialModuleEnabled : wallpaper.modificationsEnabled();
    }

    private boolean active(Context context) {
        return hasTheme() && dark(context.getResources());
    }

    private boolean darkOverlayPage(View view) {
        boolean settings = SETTINGS.equals(packageName);
        View root = view.getRootView();
        if (!packageName.equals(view.getContext().getPackageName())
                || !(root.getLayoutParams() instanceof WindowManager.LayoutParams params)
                || params.type != WindowManager.LayoutParams.TYPE_BASE_APPLICATION) {
            return false;
        }
        if (BROWSER.equals(packageName) && (isBrowserWebAnchor(view, root) || !dark(view.getResources()))) {
            return false;
        }
        return (!settings || SettingsPageBackgrounds.isTrackedWindow(root)
                || lockWallpaper != null && lockWallpaper.ownsPageBackground(root))
                && DarkOverlayAppearance.pageReady(lockWallpaper, settings);
    }

    private static boolean isWebViewClass(Class<?> type) {
        for (Class<?> cur = type; cur != null && cur != View.class && cur != Object.class; cur = cur.getSuperclass()) {
            String name = cur.getName().toLowerCase(Locale.ROOT);
            if (name.contains("webview") || name.contains("awcontents")
                    || name.contains("xwalk") || name.contains("geckoview")
                    || name.contains("webcontents")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBrowserWebAnchor(View view, View root) {
        for (View cur = view; cur != null; cur = cur.getParent() instanceof View parent ? parent : null) {
            if (cur instanceof WebView || isWebViewClass(cur.getClass())) {
                return true;
            }
            if (cur == root) {
                break;
            }
        }
        return hasLargeVisibleWebView(view, view.getWidth(), view.getHeight());
    }

    private static boolean hasLargeVisibleWebView(View view, int hostWidth, int hostHeight) {
        if (view == null || !view.isShown()) {
            return false;
        }
        if ((view instanceof WebView || isWebViewClass(view.getClass()))
                && view.getWidth() > 0 && view.getHeight() > 0) {
            return hostWidth <= 0 || hostHeight <= 0
                    || (view.getWidth() >= hostWidth * 0.5f && view.getHeight() >= hostHeight * 0.4f);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasLargeVisibleWebView(group.getChildAt(i), hostWidth, hostHeight)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean pageActive(Context context) {
        LockWallpaper wallpaper = lockWallpaper;
        return wallpaper != null && wallpaper.enabled();
    }

    private boolean followsAlternate() {
        LockWallpaper wallpaper = lockWallpaper;
        return wallpaper != null && wallpaper.hasAlternate();
    }

    private boolean settingsBackgroundAllowed(Resources resources) {
        LockWallpaper wallpaper = lockWallpaper;
        return wallpaper != null && wallpaper.enabled();
    }

    private boolean dimWallpaper(Resources resources) {
        return enabled && modificationsEnabled() && dark(resources);
    }

    private boolean dark(Resources resources) {
        return dark(resources, BROWSER.equals(packageName));
    }

    private static boolean dark(Resources resources, boolean systemOnly) {
        return ThemeBackgrounds.systemNight(resources)
                && (systemOnly || resources.getConfiguration().isNightModeActive());
    }

    private static Drawable themedSurface(Resources resources, int id, String expectedName) {
        try {
            if (expectedName.equals(resources.getResourceEntryName(id))) {
                Drawable drawable = resources.getDrawable(id, null);
                Drawable current = drawable.getCurrent();
                if (current instanceof DrawableWrapper wrapper && !(current instanceof DimmedSurface)) {
                    current = wrapper.getDrawable();
                }
                if (current instanceof DimmedSurface || isBitmapSurface(current)) {
                    return drawable;
                }
            }
        } catch (Resources.NotFoundException unavailable) {
            // The original app surface remains available.
        }
        return null;
    }

    private static boolean isBitmapSurface(Object value) {
        return value instanceof NinePatchDrawable || value instanceof BitmapDrawable;
    }

    private Drawable pageWallpaper(Resources resources) {
        return pageWallpaper(resources, true);
    }

    private Drawable pageWallpaper(Resources resources, boolean followLockWallpaper) {
        boolean browser = BROWSER.equals(packageName);
        String name = browser ? "coui_window_background_selector"
                : "coui_window_background_with_card_selector";
        int id = switch (packageName) {
            case INCALL, CONTACTS, MMS -> ResourceIds.resolve(resources, packageName, "drawable", name);
            default -> 0;
        };
        // These pages set their background in code and may never request a themed window resource.
        PageImage image = pageImage(name + ".9.png", dark(resources));
        Drawable background;
        if (image != null) {
            background = image.chunk() == null ? new BitmapDrawable(resources, image.bitmap())
                    : new NinePatchDrawable(resources, image.bitmap(), image.chunk(), image.padding(), null);
            if (image.dim() && enabled) {
                background = new DimmedSurface(background, resources, browser, this::modificationsEnabled);
            }
        } else {
            background = id == 0 ? null : themedSurface(resources, id, name);
        }
        LockWallpaper follow = lockWallpaper;
        return !followLockWallpaper || follow == null ? background
                : follow.wrap(background, true, () -> dimWallpaper(resources));
    }

    private synchronized PageImage pageImage(String name, boolean night) {
        long modified = archive.lastModified();
        long size = archive.length();
        if (modified != pageArchiveModified || size != pageArchiveSize || night != pageArchiveNight) {
            pageArchiveModified = modified;
            pageArchiveSize = size;
            pageArchiveNight = night;
            pageImage = readPageImage(name, night);
        }
        return pageImage;
    }

    private PageImage readPageImage(String name, boolean night) {
        try (ZipFile zip = new ZipFile(archive)) {
            for (String directory : night ? List.of(ThemeBackgrounds.NIGHT, ThemeBackgrounds.DAY)
                    : List.of(ThemeBackgrounds.DAY)) {
                ZipEntry entry = zip.getEntry(directory + name);
                if (entry == null) {
                    continue;
                }
                Rect padding = new Rect();
                try (InputStream input = zip.getInputStream(entry)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(input, padding, null);
                    if (bitmap != null) {
                        byte[] chunk = bitmap.getNinePatchChunk();
                        if (chunk != null && !NinePatch.isNinePatchChunk(chunk)) {
                            chunk = null;
                        }
                        bitmap.setDensity(480);
                        return new PageImage(bitmap, chunk, padding, directory.equals(ThemeBackgrounds.DAY));
                    }
                }
            }
        } catch (IOException | RuntimeException | OutOfMemoryError unavailable) {
            // Leave the app's background in place if the theme archive cannot be read.
        }
        return null;
    }

    private static int dimColor(int color) {
        int red = ((color >>> 16) & 0xff) * ThemeBackgrounds.NIGHT_BRIGHTNESS / 255;
        int green = ((color >>> 8) & 0xff) * ThemeBackgrounds.NIGHT_BRIGHTNESS / 255;
        int blue = (color & 0xff) * ThemeBackgrounds.NIGHT_BRIGHTNESS / 255;
        return 0xff000000 | (red << 16) | (green << 8) | blue;
    }

    private static final class Overlay {
        private final Overlay parent;
        private final boolean surface;
        private final boolean noticeCard;
        private final boolean dialpadBg;
        private boolean fromZip;
        private boolean nightAsset;

        private Overlay(Overlay parent, boolean surface, boolean noticeCard, boolean dialpadBg) {
            this.parent = parent;
            this.surface = surface;
            this.noticeCard = noticeCard;
            this.dialpadBg = dialpadBg;
        }
    }

    private record PageImage(Bitmap bitmap, byte[] chunk, Rect padding, boolean dim) {}

    private record PageSurface(boolean night, Drawable background) {}

    private static final class DimmedSurface extends DrawableWrapper {
        private final Resources resources;
        private final boolean systemOnly;
        private final java.util.function.BooleanSupplier enabled;
        private boolean dimmed = true;

        private DimmedSurface(Drawable drawable, Resources resources, boolean systemOnly,
                java.util.function.BooleanSupplier enabled) {
            super(drawable.mutate());
            this.resources = resources;
            this.systemOnly = systemOnly;
            this.enabled = enabled;
            setColorFilter(ThemeBackgrounds.NIGHT_FILTER);
        }

        @Override
        public void draw(Canvas canvas) {
            boolean next = enabled.getAsBoolean() && dark(resources, systemOnly);
            if (next != dimmed) {
                dimmed = next;
                setColorFilter(next ? ThemeBackgrounds.NIGHT_FILTER : null);
            }
            super.draw(canvas);
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }
}
