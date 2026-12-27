package io.github.notificationglass;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class NativePageBackgrounds {
    private static final String CONTACTS = "com.android.contacts";
    private static final String MMS = "com.android.mms";
    private static final String CONTACT_SECTION = "header_view";
    private static final String NOTICE_COORDINATOR = "coordinator";
    private static final String NOTICE_SECOND_LIST = "second_list";
    private static final String NOTICE_APP_BAR = "appBarLayout";
    private static final String MESSAGE_BOTTOM_FADE = "bottom_floating_view_bg";
    private static final int SEARCH_DOCK = 0x7f0b0959;
    private static final int SEARCH_BOTTOM_TOOLBAR = 0x7f0b0230;
    private static final int SEARCH_AI_QUERY = 0x7f0b0167;
    private static final int SEARCH_GRADIENT_MASK = 0x7f0b0ee5;
    private static final int SIMPLE_EXIT = 0x7f0b1c58;
    private static final int SIMPLE_LIGHT_FILL = 0x7f062568;
    private static final int SIMPLE_DARK_FILL = 0x7f060660;
    private static final int BROWSER_AI_STATUS_BAR = 0x7f0b1dcc;
    private static final int BROWSER_AI_HEADER = 0x7f0b1fb5;
    private static final int BROWSER_AI_TOP_CARD = 0x7f0b0174;
    private static final String BROWSER_AI_MAIN_CONTAINER =
            "com.heytap.browser.ai.page.ai.vision.AiVisionMainViewContainer";
    private static final String BROWSER_DIRECT_HOME =
            "com.heytap.browser.main.home.normal.direct.DirectHomePageContainer";
    private static final int INCALL_ROOT = 0x7f0b014c;
    private static final int INCALL_BACKGROUND = 0x7f0b0217;
    private static final int INCALL_VIDEO = 0x7f0b052c;

    static void install(ClassLoader loader, String packageName, Predicate<Context> active,
            Predicate<Context> pageActive, BooleanSupplier followsAlternate,
            Function<Resources, Drawable> wallpaper, Supplier<LockWallpaper> follow) {
        Predicate<Context> transparent = context -> active.test(context) || followsAlternate.getAsBoolean();
        Predicate<Context> dialpadTransparent = context -> transparent.test(context) || pageActive.test(context);
        if ("com.android.contacts".equals(packageName)) {
            installSafely(hooks -> contactsSections(loader, active, hooks));
            Predicate<Context> dialpadGlassActive = context -> dialpadTransparent.test(context)
                    && usesDialpadGlass(follow.get());
            installSafely(hooks -> dialpadGlass(loader, dialpadGlassActive, hooks));
            installSafely(hooks -> immersiveDialpadBlur(loader, dialpadGlassActive, hooks));
            installSafely(hooks -> dialpadTint(loader, dialpadTransparent, follow, hooks));
            installSafely(hooks -> navigationGlass(loader, false, follow, hooks));
            installSafely(hooks -> isolateNavigation(loader, false, follow, hooks));
        } else if ("com.android.mms".equals(packageName)) {
            installSafely(hooks -> noticeHeader(loader, transparent, hooks));
            installSafely(hooks -> messageWallpaper(loader, new PageSurfaces(pageActive, wallpaper), hooks));
            installSafely(hooks -> navigationGlass(loader, true, follow, hooks));
            installSafely(hooks -> isolateNavigation(loader, true, follow, hooks));
            installSafely(hooks -> messageFooter(pageActive, follow, hooks));
        } else if ("com.heytap.browser".equals(packageName)) {
            installSafely(hooks -> browserSearch(loader, new PageSurfaces(pageActive, wallpaper), hooks));
            installSafely(hooks -> browserSimple(loader, new PageSurfaces(pageActive, wallpaper), hooks));
            installSafely(hooks -> browserAiHome(loader, new PageSurfaces(pageActive, wallpaper), hooks));
            installSafely(hooks -> browserHideSearchCard(follow, hooks));
        } else if ("com.android.incallui".equals(packageName)) {
            installSafely(hooks -> inCall(loader, new PageSurfaces(pageActive, wallpaper), hooks));
        }
    }

    private static void browserAiHome(ClassLoader loader, PageSurfaces surfaces,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> aiPage = GlassModule.load(loader, "com.heytap.browser.ai.page.vision.AiVisionContainer");
        Method attach = GlassModule.exact(View.class, "onAttachedToWindow");
        Method configuration = GlassModule.exact(View.class, "onConfigurationChanged", Configuration.class);
        Method background = GlassModule.exact(View.class, "setBackgroundDrawable", Drawable.class);
        WeakHashMap<View, Boolean> reported = new WeakHashMap<>();
        XC_MethodHook refresh = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !aiPage.isInstance(param.thisObject)) {
                    return;
                }
                View view = (View) param.thisObject;
                if (view.isAttachedToWindow() && view.getParent() instanceof View parent
                        && BROWSER_DIRECT_HOME.equals(parent.getClass().getName())) {
                    view.post(() -> {
                        if (!view.isAttachedToWindow()) {
                            return;
                        }
                        boolean show = surfaces.wallpaper(view, true);
                        surfaces.clearBrowserFill(view.findViewById(BROWSER_AI_STATUS_BAR), show);
                        surfaces.clearBrowserFill(view.findViewById(BROWSER_AI_HEADER), show);
                        clearBrowserAiTopBars(view, parent, surfaces, show);
                        view.postDelayed(() -> {
                            if (view.isAttachedToWindow()) {
                                clearBrowserAiTopBars(view, parent, surfaces, surfaces.isEdited(view));
                            }
                        }, 180L);
                        if (show && reported.put(view, Boolean.TRUE) == null) {
                            XposedBridge.log("NotificationGlass: theme wallpaper applied to browser AI home");
                        }
                    });
                }
            }
        };
        GlassModule.addHook(hooks, attach, refresh);
        GlassModule.addHook(hooks, configuration, refresh);
        GlassModule.addHook(hooks, background, refresh);
    }

    private static void clearBrowserAiTopBars(View aiView, View parent, PageSurfaces surfaces, boolean show) {
        float density = aiView.getResources().getDisplayMetrics().density;
        int maxTop = Math.round(120f * density);
        int maxHeight = Math.round(160f * density);
        int refWidth = Math.max(aiView.getWidth(), parent != null ? parent.getWidth() : 0);
        scanBrowserTopBars(aiView, aiView, parent, refWidth, maxTop, maxHeight, 0, surfaces, show);
        if (parent instanceof ViewGroup) {
            scanBrowserTopBars(parent, aiView, parent, refWidth, maxTop, maxHeight, 0, surfaces, show);
        }
    }

    private static void scanBrowserTopBars(View node, View aiView, View parent, int refWidth,
            int maxTop, int maxHeight, int depth, PageSurfaces surfaces, boolean show) {
        if (node == null || depth > 4) {
            return;
        }
        if (node != aiView && node != parent) {
            int w = node.getWidth();
            int h = node.getHeight();
            ViewGroup.LayoutParams lp = node.getLayoutParams();
            boolean wide = (refWidth > 0 && w >= refWidth * 0.85f)
                    || (w == 0 && lp != null && lp.width == ViewGroup.LayoutParams.MATCH_PARENT);
            boolean topBand = node.getTop() <= maxTop && h <= maxHeight;
            if (wide && topBand) {
                surfaces.clearBrowserFill(node, show);
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child != aiView) {
                    scanBrowserTopBars(child, aiView, parent, refWidth, maxTop, maxHeight, depth + 1, surfaces, show);
                }
            }
        }
    }

    private static void browserHideSearchCard(Supplier<LockWallpaper> follow,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        AtomicBoolean hideEnabled = new AtomicBoolean(false);
        AtomicBoolean observerRegistered = new AtomicBoolean(false);
        WeakHashMap<View, Boolean> trackedCards = new WeakHashMap<>();
        Runnable syncAndInvalidate = () -> {
            List<View> snapshot;
            synchronized (trackedCards) {
                snapshot = new ArrayList<>(trackedCards.keySet());
            }
            for (View card : snapshot) {
                if (card != null) {
                    card.postInvalidate();
                }
            }
        };
        java.util.function.Consumer<Context> refreshPref = ctx -> {
            if (ctx != null) {
                hideEnabled.set(ThemePreferences.readBrowserHideSearchCard(ctx));
            }
            syncAndInvalidate.run();
        };
        java.util.function.Consumer<View> ensureObserver = view -> {
            if (!observerRegistered.compareAndSet(false, true)) {
                return;
            }
            Context appCtx = view.getContext() != null ? view.getContext().getApplicationContext() : null;
            Context target = appCtx != null ? appCtx : view.getContext();
            if (target == null) {
                observerRegistered.set(false);
                return;
            }
            hideEnabled.set(ThemePreferences.readBrowserHideSearchCard(target));
            try {
                ContentObserver obs = new ContentObserver(new Handler(Looper.getMainLooper())) {
                    @Override
                    public void onChange(boolean selfChange, Uri uri) {
                        refreshPref.accept(target);
                    }
                };
                for (Uri uri : new Uri[] {
                        ThemePreferences.browserHideSearchCardUri(),
                        ThemePreferences.moduleUri(),
                        ThemePreferences.scopesUri()
                }) {
                    if (uri != null) {
                        target.getContentResolver().registerContentObserver(uri, false, obs);
                    }
                }
            } catch (RuntimeException error) {
                XposedBridge.log(error);
            }
        };
        XC_MethodHook suppressDraw = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof View view) || !isBrowserTopSearchCard(view)) {
                    return;
                }
                synchronized (trackedCards) {
                    trackedCards.put(view, Boolean.TRUE);
                }
                ensureObserver.accept(view);
                if (!hideEnabled.get()) {
                    return;
                }
                LockWallpaper wp = follow.get();
                boolean modActive = wp != null
                        ? wp.modificationsEnabled()
                        : ThemePreferences.isModuleEffective(view.getContext());
                if (modActive) {
                    // Suppress visual rendering only; keep VISIBLE, layout bounds, and touch/click handling intact.
                    param.setResult(null);
                }
            }
        };
        GlassModule.addHook(hooks, GlassModule.exact(View.class, "draw", Canvas.class), suppressDraw);
        GlassModule.addHook(hooks, GlassModule.exact(View.class, "onDraw", Canvas.class), suppressDraw);
    }

    private static boolean isBrowserTopSearchCard(View view) {
        if (!(view.getParent() instanceof View parent)
                || !BROWSER_AI_MAIN_CONTAINER.equals(parent.getClass().getName())) {
            return false;
        }
        if (view.getId() == BROWSER_AI_TOP_CARD) {
            return true;
        }
        String simple = view.getClass().getSimpleName();
        if ("BrowserDraweeView".equals(simple)) {
            return true;
        }
        if (view.getId() != View.NO_ID) {
            try {
                return "jc".equals(view.getResources().getResourceEntryName(view.getId()));
            } catch (Resources.NotFoundException ignored) {
            }
        }
        return false;
    }

    private static void inCall(ClassLoader loader, PageSurfaces surfaces,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> activity = GlassModule.load(loader, "com.android.incallui.OplusInCallActivity");
        Method create = GlassModule.exact(activity, "onCreate", Bundle.class);
        Method resume = GlassModule.exact(activity, "onResume");
        Method configure = GlassModule.exact(activity, "onConfigurationChanged", Configuration.class);
        XC_MethodHook refresh = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable()) {
                    return;
                }
                Activity call = (Activity) param.thisObject;
                View root = call.findViewById(INCALL_ROOT);
                if (root == null || !(root.findViewById(INCALL_BACKGROUND) instanceof ViewGroup background)) {
                    return;
                }
                View video = root.findViewById(INCALL_VIDEO);
                Drawable current = background.getBackground();
                boolean showingVideo = video instanceof ViewGroup group && group.isShown()
                        && group.getChildCount() > 0;
                surfaces.wallpaper(background, !showingVideo && (current == null || darkFill(current)
                        || surfaces.isEdited(background)));
            }
        };
        GlassModule.addHook(hooks, create, refresh);
        GlassModule.addHook(hooks, resume, refresh);
        GlassModule.addHook(hooks, configure, refresh);
    }

    private static void browserSimple(ClassLoader loader, PageSurfaces surfaces,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> simple = GlassModule.load(loader, "com.heytap.browser.main.home.simple.ui.SimpleFrame");
        Method attach = GlassModule.exact(simple, "onAttachedToWindow");
        Method inflate = GlassModule.exact(simple, "onFinishInflate");
        Method configuration = GlassModule.exact(simple, "onConfigurationChanged", Configuration.class);
        Method update = GlassModule.exact(simple, "updateFromThemeMode", int.class);
        Method backgroundResource = GlassModule.exact(View.class, "setBackgroundResource", int.class);
        XC_MethodHook refresh = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!param.hasThrowable() && view.findViewById(SIMPLE_EXIT) != null) {
                    surfaces.wallpaper(view, true);
                }
            }
        };
        GlassModule.addHook(hooks, attach, refresh);
        GlassModule.addHook(hooks, inflate, refresh);
        GlassModule.addHook(hooks, configuration, refresh);
        GlassModule.addHook(hooks, update, refresh);
        GlassModule.addHook(hooks, backgroundResource, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                int resource = (int) param.args[0];
                if (!param.hasThrowable() && (resource == SIMPLE_LIGHT_FILL || resource == SIMPLE_DARK_FILL)
                        && simple.isInstance(param.thisObject)) {
                    surfaces.wallpaper((View) param.thisObject, true);
                }
            }
        });
    }

    private static void browserSearch(ClassLoader loader, PageSurfaces surfaces,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> root = GlassModule.load(loader, "com.heytap.browser.app.search.home.SearchRootContainer");
        Class<?> dock = GlassModule.load(loader,
                "com.heytap.browser.app.search.home.dock.DockConstraintLayoutPage");
        Method updateRoot = GlassModule.exact(root, "updateFromThemeMode", int.class);
        Method updateDock = GlassModule.exact(dock, "updateFromThemeMode", int.class);
        Method inflateDock = GlassModule.exact(dock, "onFinishInflate");
        Method configureDock = GlassModule.exact(dock, "onConfigurationChanged", Configuration.class);
        GlassModule.addHook(hooks, updateRoot, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!param.hasThrowable()) {
                    Drawable background = view.getBackground();
                    surfaces.wallpaper(view, background == null || stockBrowserFill(background)
                            || surfaces.isEdited(view));
                }
            }
        });
        XC_MethodHook updatePage = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (param.hasThrowable() || view.getId() != SEARCH_DOCK) {
                    return;
                }
                Drawable background = view.getBackground();
                boolean show = surfaces.wallpaper(view,
                        background == null || stockBrowserFill(background) || surfaces.isEdited(view));
                surfaces.clearBrowserFill(view.findViewById(SEARCH_BOTTOM_TOOLBAR), show);
                surfaces.clearBrowserFill(view.findViewById(SEARCH_AI_QUERY), show);
                View mask = view.findViewById(SEARCH_GRADIENT_MASK);
                if (mask != null) {
                    if (show && mask.getBackground() instanceof GradientDrawable) {
                        surfaces.replace(mask, null);
                    } else if (!show) {
                        surfaces.restore(mask);
                    }
                }
            }
        };
        GlassModule.addHook(hooks, updateDock, updatePage);
        GlassModule.addHook(hooks, inflateDock, updatePage);
        GlassModule.addHook(hooks, configureDock, updatePage);
    }

    private static void messageWallpaper(ClassLoader loader, PageSurfaces surfaces,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> notice = GlassModule.load(loader, "com.oplus.mms.tab.i");
        Class<?> inbox = GlassModule.load(loader, "com.android.mms.ui.conversationlist.i");
        Class<?> fragment = GlassModule.load(loader, "androidx.fragment.app.Fragment");
        Class<?> listFragment = GlassModule.load(loader, "com.oplus.mms.conversationlist.ui.fragment.t");
        Class<?> coordinator = GlassModule.load(loader, "com.oplus.mms.widget.CustomCoordinatorLayout");
        Method getView = GlassModule.exact(fragment, "getView");
        Method created = GlassModule.exact(listFragment, "onViewCreated", View.class, Bundle.class);
        Method resume = GlassModule.exact(listFragment, "onResume");
        Method configuration = GlassModule.exact(listFragment, "onConfigurationChanged", Configuration.class);
        GlassModule.addHook(hooks, created, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && (notice.isInstance(param.thisObject)
                        || inbox.isInstance(param.thisObject))) {
                    applyMessageWallpaper((View) param.args[0], coordinator, surfaces);
                }
            }
        });
        XC_MethodHook refresh = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (!param.hasThrowable() && (notice.isInstance(param.thisObject)
                        || inbox.isInstance(param.thisObject))
                        && getView.invoke(param.thisObject) instanceof View root) {
                    root.post(() -> {
                        try {
                            applyMessageWallpaper(root, coordinator, surfaces);
                        } catch (RuntimeException | LinkageError unavailable) {
                            XposedBridge.log(unavailable);
                        }
                    });
                }
            }
        };
        GlassModule.addHook(hooks, resume, refresh);
        GlassModule.addHook(hooks, configuration, refresh);
    }

    private static void applyMessageWallpaper(View root, Class<?> coordinator, PageSurfaces surfaces) {
        if (!coordinator.isInstance(root) || !ResourceIds.matchesId(root, MMS, NOTICE_COORDINATOR)) {
            return;
        }
        boolean show = surfaces.wallpaper(root, true);
        surfaces.clearFill(ResourceIds.findByName(root, MMS, NOTICE_SECOND_LIST), show);
        surfaces.clearFill(root.findViewById(android.R.id.list), show);
        surfaces.clearFill(ResourceIds.findByName(root, MMS, NOTICE_APP_BAR), show);
    }

    private static boolean darkFill(Drawable background) {
        Drawable current = background == null ? null : background.getCurrent();
        int color;
        if (current instanceof ColorDrawable fill) {
            color = fill.getColor();
        } else if (current instanceof GradientDrawable shape && shape.getColors() == null) {
            ColorStateList colors = shape.getColor();
            if (colors == null) {
                return false;
            }
            color = colors.getColorForState(shape.getState(), colors.getDefaultColor());
        } else {
            return false;
        }
        int gray = Color.blue(color);
        return Color.alpha(color) == 255 && gray <= 51
                && Color.red(color) == gray && Color.green(color) == gray;
    }

    private static boolean lightFill(Drawable background) {
        if (!(background instanceof ColorDrawable fill)) {
            return false;
        }
        int color = fill.getColor();
        if (Color.alpha(color) != 255) {
            return false;
        }
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int min = Math.min(r, Math.min(g, b));
        int max = Math.max(r, Math.max(g, b));
        return min >= 232 && (max - min) <= 14;
    }

    private static boolean stockBrowserFill(Drawable background) {
        return darkFill(background) || lightFill(background);
    }

    private static final class PageSurfaces {
        private final Predicate<Context> active;
        private final Function<Resources, Drawable> loadWallpaper;
        private final WeakHashMap<View, Edit> edits = new WeakHashMap<>();

        private PageSurfaces(Predicate<Context> active, Function<Resources, Drawable> loadWallpaper) {
            this.active = active;
            this.loadWallpaper = loadWallpaper;
        }

        boolean wallpaper(View view, boolean allowed) {
            if (!allowed || !active.test(view.getContext())) {
                restore(view);
                return false;
            }
            if (isEdited(view)) {
                return true;
            }
            Drawable wallpaper = loadWallpaper.apply(view.getResources());
            if (wallpaper == null) {
                return false;
            }
            replace(view, wallpaper);
            return true;
        }

        boolean isEdited(View view) {
            Edit edit = edits.get(view);
            return edit != null && view.getBackground() == edit.replacement();
        }

        void clearFill(View view, boolean enabled) {
            if (view != null) {
                if (enabled && darkFill(view.getBackground())) {
                    replace(view, null);
                } else if (!enabled) {
                    restore(view);
                }
            }
        }

        void clearBrowserFill(View view, boolean enabled) {
            if (view != null) {
                if (enabled && stockBrowserFill(view.getBackground())) {
                    replace(view, null);
                } else if (!enabled) {
                    restore(view);
                }
            }
        }

        void replace(View view, Drawable replacement) {
            Drawable current = view.getBackground();
            if (current == replacement) {
                return;
            }
            Edit previous = edits.get(view);
            Drawable original = previous != null && current == previous.replacement()
                    ? previous.original() : current;
            setBackground(view, replacement);
            edits.put(view, new Edit(original, replacement));
        }

        void restore(View view) {
            Edit edit = edits.remove(view);
            if (edit != null && view.getBackground() == edit.replacement()) {
                setBackground(view, edit.original());
            }
        }

        private static void setBackground(View view, Drawable drawable) {
            boolean relative = view.isPaddingRelative();
            int left = relative ? view.getPaddingStart() : view.getPaddingLeft();
            int right = relative ? view.getPaddingEnd() : view.getPaddingRight();
            int top = view.getPaddingTop();
            int bottom = view.getPaddingBottom();
            view.setBackground(drawable);
            if (relative) {
                view.setPaddingRelative(left, top, right, bottom);
            } else {
                view.setPadding(left, top, right, bottom);
            }
        }

        private record Edit(Drawable original, Drawable replacement) {}
    }

    private static void contactsSections(ClassLoader loader, Predicate<Context> active,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> binding = GlassModule.load(loader, "com.oplus.aiunit.vision.dk1");
        Method paintSection = GlassModule.exact(binding, "b", TextView.class, Drawable.class);
        Method bindSection = GlassModule.exact(GlassModule.load(loader,
                "com.android.contacts.databinding.ContactsMainListItemWithHeaderBindingImpl"),
                "executeBindings");
        Method bindStarSection = GlassModule.exact(GlassModule.load(loader,
                "com.android.contacts.databinding.ContactsMainListItemWithHeaderStarBindingImpl"),
                "executeBindings");
        GlassModule.addHook(hooks, paintSection, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                TextView section = (TextView) param.args[0];
                if (!param.hasThrowable() && ResourceIds.matchesId(section, CONTACTS, CONTACT_SECTION)
                        && active.test(section.getContext())) {
                    section.setBackgroundColor(Color.TRANSPARENT);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(bindSection);
        GlassModule.deoptimizeIfAvailable(bindStarSection);
    }

    private static boolean usesDialpadGlass(LockWallpaper follow) {
        if (follow == null) {
            return true;
        }
        return follow.backgroundMode() == SurfaceOptions.COLOR
                ? SurfaceOptions.isGlass(follow.cardMode())
                : follow.cardMode() != SurfaceOptions.COLOR;
    }

    private static void dialpadGlass(ClassLoader loader, Predicate<Context> active,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> params = GlassModule.load(loader,
                "com.customize.contacts.material.MaterialDialpadParams");
        Method select = GlassModule.exact(params, "i", Context.class);
        Class<?> effect = select.getReturnType();
        Method radius = GlassModule.exact(effect.getSuperclass(), "getBlurRadius", Context.class);
        Constructor<?> glass = effect.getDeclaredConstructor(float.class, String.class,
                BlendMode.class, String.class, BlendMode.class);
        glass.setAccessible(true);
        Class<?> helper = GlassModule.load(loader,
                "com.customize.contacts.material.MaterialDialpadHelper");
        Class<?> panel = GlassModule.load(loader, "com.customize.contacts.widget.DialpadPanelLayout");
        Method applyBlur = GlassModule.exact(helper, "e");
        Method drawPanel = GlassModule.exact(panel, "onDraw", Canvas.class);
        Method bottomColor = GlassModule.exact(panel, "getBottomColor");
        GlassModule.addHook(hooks, select, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                Context context = (Context) param.args[0];
                Object stock = param.getResult();
                if (!param.hasThrowable() && stock != null && active.test(context)) {
                    float blurRadius = (float) radius.invoke(stock, context);
                    param.setResult(glass.newInstance(blurRadius, "#18FFFFFF", BlendMode.SRC_OVER,
                            "#00000000", BlendMode.SRC_OVER));
                }
            }
        });
        GlassModule.addHook(hooks, bottomColor, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!param.hasThrowable() && active.test(view.getContext())) {
                    param.setResult(Color.TRANSPARENT);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(applyBlur);
        GlassModule.deoptimizeIfAvailable(drawPanel);
    }

    private static void immersiveDialpadBlur(ClassLoader loader, Predicate<Context> active,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> helper = GlassModule.load(loader, "com.customize.contacts.material.MaterialDialpadHelper");
        Class<?> theme = GlassModule.load(loader, "com.oplus.aiunit.vision.dh7");
        Class<?> material = GlassModule.load(loader, "com.coui.appcompat.COUIMaterialEffect");
        Class<?> params = GlassModule.load(loader, "com.customize.contacts.material.MaterialDialpadParams");
        Method immersive = GlassModule.exact(theme, "a");
        Method supported = GlassModule.exact(material, "canApplyBackgroundRenderEffect");
        Method setBackdrop = GlassModule.exact(material, "setBackgroundRenderEffect", RenderEffect.class, View.class);
        Method select = GlassModule.exact(params, "i", Context.class);
        Method radius = GlassModule.exact(select.getReturnType().getSuperclass(), "getBlurRadius", Context.class);
        Method refresh = GlassModule.exact(helper, "e");
        var viewField = GlassModule.field(helper, "a");
        var suspended = GlassModule.field(helper, "c");
        WeakHashMap<View, Boolean> installed = new WeakHashMap<>();
        GlassModule.addHook(hooks, refresh, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (param.hasThrowable() || !(viewField.get(param.thisObject) instanceof View view)) return;
                Context context = view.getContext();
                if (suspended.getBoolean(param.thisObject) || !active.test(context)
                        || !Boolean.TRUE.equals(immersive.invoke(null))
                        || !Boolean.TRUE.equals(supported.invoke(null)) || !allowsDialpadBlur(context)) {
                    installed.remove(view);
                    return;
                }

                // The immersive path has just cleared the effect and kept the rounded native outline.
                Object stock = select.invoke(null, context);
                if (stock == null) return;
                float pixels = (float) radius.invoke(stock, context);
                if (!Float.isFinite(pixels) || pixels <= 0f) return;
                RenderEffect blur = RenderEffect.createBlurEffect(pixels, pixels, Shader.TileMode.MIRROR);
                setBackdrop.invoke(null, blur, view);
                view.invalidate();
                if (installed.put(view, Boolean.TRUE) == null) {
                    Log.i("NotificationGlass", "Contacts dialpad backdrop radius=" + pixels
                            + " view=" + view.getClass().getSimpleName());
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(refresh);
    }

    private static boolean allowsDialpadBlur(Context context) {
        var resolver = context.getContentResolver();
        return Settings.System.getInt(resolver, "system_material_blur_enable", 1) != 0
                && Settings.System.getInt(resolver, "super_powersave_mode_state", 0) == 0
                && Settings.Global.getInt(resolver, "disable_window_blurs", 0) == 0
                && Settings.Global.getInt(resolver, "low_power", 0) == 0;
    }

    private static void dialpadTint(ClassLoader loader, Predicate<Context> transparent,
            Supplier<LockWallpaper> wallpaper, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> params = GlassModule.load(loader, "com.customize.contacts.material.MaterialDialpadParams");
        Class<?> panel = GlassModule.load(loader, "com.customize.contacts.widget.DialpadPanelLayout");
        Method colorLayer = GlassModule.exact(params, "A", Context.class, int.class, String.class);
        Method drawPanel = GlassModule.exact(panel, "onDraw", Canvas.class);
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        GlassModule.addHook(hooks, colorLayer, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.getResult() instanceof String value
                        && param.args[2] instanceof String name && name.startsWith("dialpad_background_color_layer")) {
                    LockWallpaper follow = wallpaper.get();
                    if (param.args[0] instanceof Context context && transparent.test(context)
                            && usesDialpadGlass(follow)) {
                        param.setResult("#00000000");
                        return;
                    }
                    param.setResult(ThemeColors.apply(value, ThemeColors.accent(follow)));
                }
            }
        });
        XC_MethodHook recolor = new XC_MethodHook() {
            private final String saved = NativePageBackgrounds.class.getName() + ".dialpadLayer";
            private int appliedAccent = -1;
            private Paint paint;
            private final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path panelShape = new Path();
            private final RectF panelArea = new RectF();
            private final float[] panelRadii = new float[8];

            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!panel.isInstance(param.thisObject)) {
                    return;
                }
                View view = (View) param.thisObject;
                LockWallpaper follow = wallpaper.get();
                if (follow != null) {
                    follow.observeView(view);
                }
                if (follow != null && follow.backgroundMode() == SurfaceOptions.COLOR) {
                    if (view.getWidth() > 0 && view.getHeight() > 0) {
                        if (drawPanel.equals(param.method)) {
                            drawColorDialpad((Canvas) param.args[0], view, follow);
                        }
                        param.setResult(null);
                    }
                    return;
                }
                if (transparent.test(view.getContext()) && usesDialpadGlass(follow)) {
                    if (follow != null && follow.supportsGlassSampling()
                            && view.getWidth() > 0 && view.getHeight() > 0) {
                        if (drawPanel.equals(param.method)) {
                            drawGlassDialpad((Canvas) param.args[0], view, follow);
                        }
                        param.setResult(null);
                    } else if (drawPanel.equals(param.method)) {
                        param.setResult(null);
                    }
                    return;
                }
                if (follow == null) {
                    return;
                }
                int accent = follow.accent();
                if (accent < 0 || view.getWidth() == 0 || view.getHeight() == 0
                        || (drawBackground.equals(param.method) && view.getBackground() == null)) {
                    return;
                }
                if (accent != appliedAccent) {
                    paint = ThemeColors.layerPaint(accent);
                    appliedAccent = accent;
                }
                Canvas canvas = (Canvas) param.args[0];
                param.setObjectExtra(saved, canvas.saveLayer(view.getScrollX(), view.getScrollY(),
                        view.getScrollX() + view.getWidth(), view.getScrollY() + view.getHeight(), paint));
            }

            private final Rect dialpadBounds = new Rect();
            private final float[] dialpadCorners = new float[4];

            private void drawGlassDialpad(Canvas canvas, View view, LockWallpaper follow) {
                float density = view.getResources().getDisplayMetrics().density;
                float left = view.getScrollX();
                float top = view.getScrollY();
                panelArea.set(left, top, left + view.getWidth(), top + view.getHeight());
                dialpadBounds.set(Math.round(panelArea.left), Math.round(panelArea.top),
                        Math.round(panelArea.right), Math.round(panelArea.bottom));
                float radius = Math.min(24f * density, Math.min(panelArea.width() * .5f, panelArea.height()));
                panelRadii[0] = panelRadii[1] = panelRadii[2] = panelRadii[3] = radius;
                panelRadii[4] = panelRadii[5] = panelRadii[6] = panelRadii[7] = 0f;
                panelShape.rewind();
                panelShape.addRoundRect(panelArea, panelRadii, Path.Direction.CW);
                dialpadCorners[0] = radius;
                dialpadCorners[1] = radius;
                dialpadCorners[2] = 0f;
                dialpadCorners[3] = 0f;
                boolean dim = follow.isWindowDimmed(view);
                // Composite translucent glass over the wallpaper, never over call log text.
                int base = canvas.save();
                try {
                    canvas.clipPath(panelShape);
                    canvas.drawColor(dim ? 0xff161821 : 0xffe3e5ec);
                    follow.drawGeneralPageBackdrop(canvas, dialpadBounds, view, dim, 255);
                } finally {
                    canvas.restoreToCount(base);
                }
                if (follow.cardMode() == SurfaceOptions.FLAT_GLASS) {
                    if (MaterialParams.current().glassBlur() > 0) {
                        LiquidGlass.drawFlatGlassBackdrop(canvas, view, dialpadBounds, dialpadCorners, panelShape,
                                follow.shadeGlassOpacity(255),
                                (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
                    }
                    LiquidGlass.drawFlatGlassOverlay(canvas, view, dialpadBounds, dialpadCorners, panelShape, 255, false);
                    return;
                }
                boolean refracted = LiquidGlass.drawRefractedBackdrop(canvas, view, dialpadBounds,
                        dialpadCorners, panelShape, 9f, 20f, 22f, .34f, follow.shadeGlassOpacity(255),
                        (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
                if (!refracted) {
                    int save = canvas.save();
                    try {
                        canvas.clipPath(panelShape);
                        follow.drawCardBackdrop(canvas, dialpadBounds, view);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                }
                LiquidGlass.drawSpecularOverlay(canvas, view, dialpadBounds, dialpadCorners, panelShape,
                        true, !refracted, 255, 0x46101826);
            }

            private void drawColorDialpad(Canvas canvas, View view, LockWallpaper follow) {
                float density = view.getResources().getDisplayMetrics().density;
                float left = view.getScrollX();
                float top = view.getScrollY();
                panelArea.set(left, top, left + view.getWidth(), top + view.getHeight());
                float radius = Math.min(24f * density, Math.min(panelArea.width() * .5f, panelArea.height()));
                panelRadii[0] = panelRadii[1] = panelRadii[2] = panelRadii[3] = radius;
                panelShape.rewind();
                panelShape.addRoundRect(panelArea, panelRadii, Path.Direction.CW);

                boolean glass = SurfaceOptions.isGlass(follow.cardMode());
                boolean night = ThemeBackgrounds.systemNight(view.getResources());
                SurfacePalette palette = follow.surfacePalette(night);
                panelPaint.setStyle(Paint.Style.FILL);
                panelPaint.setColor(glass ? palette.dialpadGlassFill() : palette.dialpadFill());
                canvas.drawPath(panelShape, panelPaint);
                if (glass) {
                    panelPaint.setColor(0x0effffff);
                    canvas.drawPath(panelShape, panelPaint);
                }
                float stroke = (glass ? 1.2f : 1f) * density;
                float half = stroke * 0.5f;
                panelArea.set(left + half, top + half, left + view.getWidth() - half, top + view.getHeight() + radius);
                float sr = Math.max(0f, radius - half);
                int save = canvas.save();
                try {
                    canvas.clipRect(left, top, left + view.getWidth(), top + view.getHeight() - density);
                    panelPaint.setStyle(Paint.Style.STROKE);
                    panelPaint.setStrokeWidth(stroke);
                    panelPaint.setColor(glass ? 0x38ffffff : palette.dialpadStroke());
                    canvas.drawRoundRect(panelArea, sr, sr, panelPaint);
                } finally {
                    canvas.restoreToCount(save);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra(saved) instanceof Integer count) {
                    ((Canvas) param.args[0]).restoreToCount(count);
                }
            }
        };
        GlassModule.addHook(hooks, drawPanel, recolor);
        GlassModule.addHook(hooks, drawBackground, recolor);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
    }

    private static void navigationGlass(ClassLoader loader, boolean messages,
            Supplier<LockWallpaper> wallpaper, List<XC_MethodHook.Unhook> hooks)
            throws ReflectiveOperationException {
        Class<?> menu = GlassModule.load(loader,
                "com.coui.appcompat.bottomfloatingnavigationbar.BaseBottomFloatingMenuView");
        var drawableMode = GlassModule.field(menu, messages ? "x" : "mIsDrawableMaterialEffect");
        Method refresh = GlassModule.exact(menu, messages ? "J" : "refreshThemeAppearance");
        Method blur = GlassModule.exact(menu, messages ? "Q" : "updateBlurEffect");
        Method drawableEffect = GlassModule.exact(menu, "setIsDrawableMaterialEffect", boolean.class);
        Method drawStroke = GlassModule.exact(menu, messages ? "i" : "drawPanelStroke", Canvas.class);
        Method shadow = GlassModule.exact(menu, messages ? "T" : "updateOuterShadow");
        var bounds = GlassModule.field(menu, messages ? "b" : "mBackgroundBounds");
        var mask = GlassModule.field(menu, messages ? "a" : "mBackgroundPath");
        Method panelBackground = GlassModule.exact(menu, messages ? "d" : "applyPanelBackground");
        WeakHashMap<View, Boolean> originalModes = new WeakHashMap<>();
        XC_MethodHook useDrawnBackground = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                if (drawableEffect.equals(param.method)) {
                    if (hasNavigationTheme(wallpaper)) {
                        originalModes.put(view, (Boolean) param.args[0]);
                        param.args[0] = true;
                    } else {
                        originalModes.remove(view);
                    }
                } else if (hasNavigationTheme(wallpaper)) {
                    // This COUI branch clears the platform material owned by the full menu view.
                    originalModes.putIfAbsent(view, drawableMode.getBoolean(view));
                    drawableMode.setBoolean(view, true);
                } else {
                    Boolean original = originalModes.remove(view);
                    if (original != null) {
                        drawableMode.setBoolean(view, original);
                    }
                }
            }
        };
        GlassModule.addHook(hooks, drawableEffect, useDrawnBackground);
        GlassModule.addHook(hooks, blur, useDrawnBackground);
        GlassModule.addHook(hooks, shadow, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hasNavigationTheme(wallpaper)) {
                    ((View) param.thisObject).setElevation(0f);
                    param.setResult(null);
                }
            }
        });
        GlassModule.addHook(hooks, panelBackground, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && hasNavigationTheme(wallpaper)) {
                    View view = (View) param.thisObject;
                    int start = view.getPaddingStart();
                    int top = view.getPaddingTop();
                    int end = view.getPaddingEnd();
                    int bottom = view.getPaddingBottom();
                    view.setBackground(null);
                    view.setPaddingRelative(start, top, end, bottom);
                }
            }
        });
        GlassModule.addHook(hooks, drawStroke, new XC_MethodHook() {
            private final Rect area = new Rect();
            private boolean reported;

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                LockWallpaper follow = wallpaper.get();
                if (follow == null || !follow.hasAppliedTheme()) {
                    return;
                }
                View view = (View) param.thisObject;
                RectF rect = (RectF) bounds.get(view);
                Path path = (Path) mask.get(view);
                param.setResult(null);
                if (rect == null || rect.isEmpty() || path == null || path.isEmpty()) {
                    return;
                }
                rect.roundOut(area);
                if (!area.intersect(0, 0, view.getWidth(), view.getHeight())) {
                    return;
                }
                Canvas canvas = (Canvas) param.args[0];
                LiquidGlass.drawLiquidCapsule(canvas, view, follow, area, path, area.height() * .5f);
                if (!reported) {
                    Log.i("NotificationGlass", "Liquid glass navigation menu for " + view.getContext().getPackageName());
                    reported = true;
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(refresh);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(menu, "onDraw", Canvas.class));
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(menu, "onAttachedToWindow"));
        GlassModule.deoptimizeIfAvailable(blur);
    }

    private static boolean hasNavigationTheme(Supplier<LockWallpaper> wallpaper) {
        LockWallpaper follow = wallpaper.get();
        return follow != null && follow.hasAppliedTheme();
    }

    private static void isolateNavigation(ClassLoader loader, boolean messages, Supplier<LockWallpaper> wallpaper,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> bar = GlassModule.load(loader,
                "com.coui.appcompat.bottomfloatingnavigationbar.COUIBottomFloatingNavigationBar");
        Method clear = GlassModule.exact(bar, messages ? "G" : "clearMeltBallParams");
        Method merge = GlassModule.exact(bar, messages ? "n0" : "setMeltBallParams");
        Method drawOrder = GlassModule.exact(bar, messages ? "m0" : "setMeltBallDrawOrder");
        Method prepareHide = messages ? null : GlassModule.exact(bar, "prepareMeltBallHideTransition", boolean.class);
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(bar,
                messages ? "v" : "applyExpansionViewMeltBallState", boolean.class));
        GlassModule.addHook(hooks, merge, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                if (hasNavigationTheme(wallpaper)) {
                    clear.invoke(param.thisObject);
                    param.setResult(null);
                }
            }
        });
        XC_MethodHook independentMenu = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hasNavigationTheme(wallpaper)) {
                    if (drawOrder.equals(param.method)) {
                        param.setResult(null);
                    } else {
                        param.args[0] = false;
                    }
                }
            }
        };
        GlassModule.addHook(hooks, drawOrder, independentMenu);
        if (prepareHide != null) {
            GlassModule.addHook(hooks, prepareHide, independentMenu);
        }
    }

    private static void messageFooter(Predicate<Context> pageActive, Supplier<LockWallpaper> wallpaper,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        GlassModule.addHook(hooks, drawBackground, new XC_MethodHook() {
            private final GradientDrawable fade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {Color.TRANSPARENT, 0x24000000});

            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!ResourceIds.matchesId(view, MMS, MESSAGE_BOTTOM_FADE)
                        && !("com.oplus.mms.business.conversationlist.ui.ConversationListNavigationView"
                                .equals(view.getClass().getName())
                        && ResourceIds.matchesId(view, MMS, "navigation_tool")
                        && ResourceIds.resolve(view.getResources(), MMS, "id", MESSAGE_BOTTOM_FADE) == 0)) {
                    return;
                }
                LockWallpaper follow = wallpaper.get();
                Drawable background = view.getBackground();
                if (follow == null || background == null || view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                follow.observeView(view);
                Canvas canvas = (Canvas) param.args[0];
                int x = view.getScrollX();
                int y = view.getScrollY();
                if (pageActive.test(view.getContext()) || follow.accent() >= 0) {
                    fade.setBounds(x, y, x + view.getWidth(), y + view.getHeight());
                    fade.setAlpha(background.getAlpha());
                    fade.draw(canvas);
                    param.setResult(null);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
    }

    private static void noticeHeader(ClassLoader loader, Predicate<Context> active,
            List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> container = GlassModule.load(loader,
                "com.oplus.mms.business.conversationlist.ui.NotiAppBarContainer");
        Class<?> colors = GlassModule.load(loader, "com.oplus.mms.business.conversationlist.ui.y");
        Method paintHeader = GlassModule.exact(container, "G1");
        Method backgroundColor = GlassModule.exact(colors, "a", Context.class, boolean.class);
        ThreadLocal<Boolean> paintingNoticeHeader = new ThreadLocal<>();
        GlassModule.addHook(hooks, paintHeader, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                paintingNoticeHeader.set(true);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                paintingNoticeHeader.remove();
            }
        });
        GlassModule.addHook(hooks, backgroundColor, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(paintingNoticeHeader.get())
                        && active.test((Context) param.args[0])) {
                    param.setResult(Color.TRANSPARENT);
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(paintHeader);
    }

    private static void installSafely(Installer installer) {
        List<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            installer.install(hooks);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                hook.unhook();
            }
            XposedBridge.log(error);
        }
    }

    private interface Installer {
        void install(List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException;
    }
}
