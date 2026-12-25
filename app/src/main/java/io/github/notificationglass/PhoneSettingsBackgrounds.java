package io.github.notificationglass;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class PhoneSettingsBackgrounds {
    static final String PACKAGE = "com.android.phone";
    private static final int ACTION_BAR_ROOT = 0x7f0a003e;
    private static final int ANDROID_CONTENT = android.R.id.content;
    private static final int FRAGMENT_CONTAINER = 0x7f0a020b;
    private static final int COORDINATOR = 0x7f0a0103;
    private static final int APP_BAR = 0x7f0a0082;
    private static final int BLUR_OVERLAY = 0x7f0a009f;
    private static final int TOOLBAR = 0x7f0a04fc;
    private static final int DIVIDER_LINE = 0x7f0a017f;
    private static final int LIST_CONTAINER = 0x0102003f;
    private static final int RECYCLER = 0x7f0a03df;
    private static final int PREF_ASSIGNMENT = 0x7f0a0085;
    private static final int PREF_STATUS_TEXT = 0x7f0a011c;
    private static final int PREF_JUMP = 0x7f0a0118;
    private static final int SIM_SLOT_1 = 0x7f0a0450;
    private static final int SIM_SLOT_2 = 0x7f0a0451;
    private static final int TEXT_PRIMARY = 0xFFFFFFFF;
    private static final int TEXT_SECONDARY = 0xB8FFFFFF;
    private static final int TEXT_DISABLED = 0x5CEAEDF2;
    private static final Set<String> TRANSPARENT_ENTRIES = Set.of(
            "action_bar_root", "content", "fragment_container", "content_frame",
            "list_container", "main_layout", "main_content_layout", "coordinator",
            "coordinator_layout", "divider_line", "recycler_view", "list",
            "preference_list", "scroll_view", "nested_scroll_view", "container");
    private static final Set<String> HEADER_ENTRIES = Set.of(
            "abl", "app_bar", "appbar", "app_bar_layout", "toolbar",
            "action_bar", "collapsing_toolbar", "toolbar_layout");
    private static final Set<String> SIM_SLOT_ENTRIES = Set.of(
            "sim_slot_1", "sim_slot_2", "sim_card_1", "sim_card_2");

    private static volatile LockWallpaper lockWallpaper;
    private static final WeakHashMap<View, Boolean> WINDOWS = new WeakHashMap<>();
    private static final AtomicBoolean RESTART_RECEIVER_REGISTERED = new AtomicBoolean();

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        ThemeColors.installNativeFastScroller(() -> lockWallpaper);
        try {
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Instrumentation.class, "callApplicationOnCreate", Application.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!param.hasThrowable() && param.args[0] instanceof Context app) {
                                registerRestartReceiver(app);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        try {
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Application.class, "onCreate"),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!param.hasThrowable() && param.thisObject instanceof Context app) {
                                registerRestartReceiver(app);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
        try {
            CardAppearance.installSettings(loader, () -> lockWallpaper,
                    view -> isCallSettings(view.getContext()) && pageWallpaperReady(view.getContext()));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        try {
            CardAppearance.installAppListResources(PACKAGE,
                    view -> isCallSettings(view.getContext()) && pageWallpaperReady(view.getContext())
                            ? lockWallpaper : null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        DarkOverlayAppearance.install(loader, PhoneSettingsBackgrounds::darkOverlayPage, view -> true, true,
                view -> ensureWallpaper(view.getContext()));

        XC_MethodHook attachActivity = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable()) {
                    attachWindow((Activity) param.thisObject);
                }
            }
        };
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(Activity.class, "onCreate", Bundle.class), attachActivity);
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(Activity.class, "onPostCreate", Bundle.class), attachActivity);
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
                                && isCallSettings(view.getContext())
                                && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                            param.args[0] = ((int) param.args[0]) & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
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
                            if (wallpaper != null && wallpaper.pageWallpaperReady()) {
                                param.args[0] = ((int) param.args[0])
                                        & ~WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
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
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        try {
            Class<?> blurOverlayClass = GlassModule.load(loader,
                    "com.coui.appcompat.toolbar.AppBarBlurOverlayView");
            XC_MethodHook hideBlurOverlay = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View view && isCallSettings(view.getContext())) {
                        LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                        wallpaper.observeView(view);
                        if (wallpaper.pageWallpaperReady()) {
                            if (view.getVisibility() != View.GONE) {
                                view.setVisibility(View.GONE);
                            }
                            param.setResult(null);
                        }
                    }
                }
            };
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(blurOverlayClass, "applyInitialAppearance"), hideBlurOverlay);
            try {
                Method blurOnDraw = GlassModule.exact(blurOverlayClass, "onDraw", Canvas.class);
                GlassModule.addHook(new ArrayList<>(), blurOnDraw, hideBlurOverlay);
                GlassModule.deoptimizeIfAvailable(blurOnDraw);
            } catch (NoSuchMethodException ignored) {
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }

        XC_MethodHook keepHeaderDrawable = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.thisObject instanceof View view
                        && isCallSettings(view.getContext())
                        && ensureWallpaper(view.getContext()).pageWallpaperReady()) {
                    if (view.willNotDraw()) {
                        view.setWillNotDraw(false);
                    }
                    if (view.getBackground() == null) {
                        view.setBackground(new ColorDrawable(Color.TRANSPARENT));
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
                    GlassModule.addHook(new ArrayList<>(), setter, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args[0] instanceof Drawable original
                                    && !(original instanceof StatusBarScrim)) {
                                param.args[0] = new StatusBarScrim((View) param.thisObject, original);
                            }
                        }
                    });
                } catch (NoSuchMethodException ignored) {
                }
                try {
                    Method updateWillNotDraw = headerClass.getDeclaredMethod("updateWillNotDraw");
                    updateWillNotDraw.setAccessible(true);
                    GlassModule.addHook(new ArrayList<>(), updateWillNotDraw, keepHeaderDrawable);
                } catch (NoSuchMethodException ignored) {
                }
                try {
                    Method onLayout = headerClass.getDeclaredMethod("onLayout",
                            boolean.class, int.class, int.class, int.class, int.class);
                    onLayout.setAccessible(true);
                    GlassModule.addHook(new ArrayList<>(), onLayout, keepHeaderDrawable);
                } catch (NoSuchMethodException ignored) {
                }
            } catch (ClassNotFoundException ignored) {
            } catch (RuntimeException | LinkageError unavailable) {
                XposedBridge.log(unavailable);
            }
        }

        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(ImageView.class, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        View view = (View) param.thisObject;
                        if (!isAppBarStatusBarView(view)) {
                            return;
                        }
                        synchronized (WINDOWS) {
                            if (!WINDOWS.containsKey(view.getRootView()) && coordinator(view) == null) {
                                return;
                            }
                        }
                        if (!isCallSettings(view.getContext())) {
                            return;
                        }
                        LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                        wallpaper.observeView(view);
                        if (!wallpaper.pageWallpaperReady()) {
                            return;
                        }
                        if (drawHeaderBackdrop((Canvas) param.args[0], view, wallpaper)) {
                            param.setResult(null);
                        }
                    }
                });

        Method drawBackground = GlassModule.exact(View.class, "drawBackground", Canvas.class);
        SettingsPageBackgrounds.hookToolbarButtonBackground(new ArrayList<>(), drawBackground, view -> {
            synchronized (WINDOWS) {
                if (!WINDOWS.containsKey(view.getRootView()) && coordinator(view) == null) {
                    return null;
                }
            }
            return isCallSettings(view.getContext()) && pageWallpaperReady(view.getContext())
                    ? lockWallpaper : null;
        });
        GlassModule.addHook(new ArrayList<>(), drawBackground,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        View view = (View) param.thisObject;
                        if (CardAppearance.isCardListView(view)) {
                            synchronized (WINDOWS) {
                                if (!WINDOWS.containsKey(view.getRootView()) && coordinator(view) == null) {
                                    return;
                                }
                            }
                            if (!isCallSettings(view.getContext())) {
                                return;
                            }
                            LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                            wallpaper.observeView(view);
                            // Never apply translucent/tinted cards or force white text over an unadapted light-grey page.
                            if (!wallpaper.pageWallpaperReady()) {
                                return;
                            }
                            if (wallpaper.cardMode() != SurfaceOptions.DEFAULT
                                    && CardAppearance.drawCardListBackground(view, (Canvas) param.args[0], wallpaper)) {
                                styleCardRow(view);
                                param.setResult(null);
                            }
                            return;
                        }
                        boolean simSlot = isSimSlotCard(view);
                        boolean statusBarView = isAppBarStatusBarView(view);
                        boolean blurOverlay = isBlurOverlay(view);
                        boolean headerBar = isHeaderBar(view);
                        boolean transparentContainer = !simSlot && !statusBarView && !blurOverlay && !headerBar
                                && isTransparentContainer(view);
                        if (!simSlot && !statusBarView && !blurOverlay && !headerBar && !transparentContainer) {
                            return;
                        }
                        synchronized (WINDOWS) {
                            if (!WINDOWS.containsKey(view.getRootView()) && coordinator(view) == null) {
                                return;
                            }
                        }
                        if (!isCallSettings(view.getContext())) {
                            return;
                        }
                        LockWallpaper wallpaper = ensureWallpaper(view.getContext());
                        wallpaper.observeView(view);
                        if (!wallpaper.pageWallpaperReady()) {
                            return;
                        }
                        if (simSlot) {
                            if (CardAppearance.drawForcedLiquidGlassRoundedCard(
                                    view, (Canvas) param.args[0], wallpaper, 18f)) {
                                styleSimSlotCard(view);
                                param.setResult(null);
                            }
                            return;
                        }
                        if (statusBarView) {
                            if (drawHeaderBackdrop((Canvas) param.args[0], view, wallpaper)) {
                                param.setResult(null);
                            }
                            return;
                        }
                        if (blurOverlay) {
                            if (view.getVisibility() != View.GONE) {
                                view.setVisibility(View.GONE);
                            }
                            param.setResult(null);
                            return;
                        }
                        if (headerBar) {
                            if (!drawHeaderBackdrop((Canvas) param.args[0], view, wallpaper)) {
                                return;
                            }
                        }
                        param.setResult(null);
                    }
                });
        GlassModule.deoptimizeIfAvailable(GlassModule.exact(View.class, "draw", Canvas.class));
        XposedBridge.log("NotificationGlass: phone settings hooks installed");
    }

    private static boolean darkOverlayPage(View view) {
        synchronized (WINDOWS) {
            return WINDOWS.containsKey(view.getRootView()) && DarkOverlayAppearance.pageReady(lockWallpaper, false);
        }
    }

    private static void attachWindow(Activity activity) {
        if (activity != null) {
            registerRestartReceiver(activity);
        }
        if (activity == null || !isCallSettingsActivity(activity)) {
            return;
        }
        Window window = activity.getWindow();
        if (window == null || window.isFloating()) {
            return;
        }
        LockWallpaper wallpaper = ensureWallpaper(activity);
        View decor = window.getDecorView();
        boolean firstAttach;
        synchronized (WINDOWS) {
            firstAttach = WINDOWS.put(decor, Boolean.TRUE) == null;
        }
        if (firstAttach) {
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
            XposedBridge.log("NotificationGlass: phone settings window wallpaper attached for "
                    + activity.getClass().getSimpleName()
                    + " (ready=" + wallpaper.pageWallpaperReady()
                    + ", bgMode=" + wallpaper.backgroundMode()
                    + ", cardMode=" + wallpaper.cardMode() + ")");
        }
        syncHeaderViews(decor, wallpaper);
        if (wallpaper.pageWallpaperReady()) {
            applyLightStatusIcons(window, decor);
            decor.post(() -> {
                if (wallpaper.pageWallpaperReady()) {
                    applyLightStatusIcons(window, decor);
                    syncHeaderViews(decor, wallpaper);
                }
            });
        }
    }

    private static void applyLightStatusIcons(Window window, View decor) {
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        }
        int flags = decor.getSystemUiVisibility();
        if ((flags & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0) {
            decor.setSystemUiVisibility(flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    private static void syncHeaderViews(View decor, LockWallpaper wallpaper) {
        if (!wallpaper.modificationsEnabled() || decor == null) {
            return;
        }
        syncHeaderTree(decor, wallpaper.pageWallpaperReady(), 0);
    }

    private static void syncHeaderTree(View node, boolean ready, int depth) {
        if (node == null || depth > 12) {
            return;
        }
        if (isBlurOverlay(node)) {
            if (ready && node.getVisibility() != View.GONE) {
                node.setVisibility(View.GONE);
            }
            return;
        }
        if (isHeaderBar(node)) {
            if (node.willNotDraw()) {
                node.setWillNotDraw(false);
            }
            if (node.getBackground() == null) {
                node.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
            if (ready && node instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child instanceof TextView tv && tv.getCurrentTextColor() != TEXT_PRIMARY) {
                        tv.setTextColor(TEXT_PRIMARY);
                    } else if (child instanceof ImageButton ib) {
                        ColorStateList cur = ib.getImageTintList();
                        if (cur == null || cur.getDefaultColor() != TEXT_PRIMARY) {
                            ib.setImageTintList(ColorStateList.valueOf(TEXT_PRIMARY));
                        }
                    } else if (isAppBarStatusBarView(child)) {
                        if (child.willNotDraw()) {
                            child.setWillNotDraw(false);
                        }
                        if (child.getBackground() == null) {
                            child.setBackground(new ColorDrawable(Color.TRANSPARENT));
                        }
                        child.invalidate();
                    }
                }
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                syncHeaderTree(group.getChildAt(i), ready, depth + 1);
            }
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

    private static void styleCardRow(View node) {
        String entry = entryName(node);
        if (node instanceof TextView tv) {
            int id = tv.getId();
            boolean secondary = id == android.R.id.summary || id == PREF_ASSIGNMENT || id == PREF_STATUS_TEXT
                    || "summary".equals(entry) || "assignment".equals(entry)
                    || entry.contains("statustext") || entry.contains("status_text")
                    || entry.contains("tail_mark") || entry.contains("summary");
            int target = !tv.isEnabled() ? TEXT_DISABLED : secondary ? TEXT_SECONDARY : TEXT_PRIMARY;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        } else if (node instanceof ImageView iv
                && (iv.getId() == PREF_JUMP || entry.contains("jump") || entry.contains("arrow"))) {
            int target = iv.isEnabled() ? TEXT_SECONDARY : TEXT_DISABLED;
            ColorStateList current = iv.getImageTintList();
            if (current == null || current.getDefaultColor() != target) {
                iv.setImageTintList(ColorStateList.valueOf(target));
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleCardRow(group.getChildAt(i));
            }
        }
    }

    private static void styleSimSlotCard(View node) {
        int id = node.getId();
        String entry = "";
        if (id != View.NO_ID) {
            try {
                entry = node.getResources().getResourceEntryName(id);
            } catch (RuntimeException ignored) {
            }
        }
        if (node instanceof TextView tv) {
            boolean secondary = entry.contains("summary");
            int target = !tv.isEnabled() ? TEXT_DISABLED : secondary ? TEXT_SECONDARY : TEXT_PRIMARY;
            if (tv.getCurrentTextColor() != target) {
                tv.setTextColor(target);
            }
        } else if (node instanceof ImageView iv && entry.contains("arrow")) {
            int target = iv.isEnabled() ? TEXT_SECONDARY : TEXT_DISABLED;
            ColorStateList current = iv.getImageTintList();
            if (current == null || current.getDefaultColor() != target) {
                iv.setImageTintList(ColorStateList.valueOf(target));
            }
        }
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                styleSimSlotCard(group.getChildAt(i));
            }
        }
    }

    private static void registerRestartReceiver(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        Context host = app != null ? app : context;
        if (!PACKAGE.equals(host.getPackageName())
                || !RESTART_RECEIVER_REGISTERED.compareAndSet(false, true)) {
            return;
        }
        try {
            IntentFilter filter = new IntentFilter(ControlActivity.RESTART_PHONE);
            filter.addAction(ControlActivity.QUERY_PHONE);
            host.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    String action = intent == null ? null : intent.getAction();
                    if (ControlActivity.QUERY_PHONE.equals(action)) {
                        if (isOrderedBroadcast()) {
                            setResult(Activity.RESULT_OK, "电话服务已注入。", null);
                        }
                        return;
                    }
                    if (!ControlActivity.RESTART_PHONE.equals(action)) {
                        return;
                    }
                    if (isOrderedBroadcast()) {
                        setResult(Activity.RESULT_OK, "电话服务即将重启。", null);
                    }
                    new Handler(Looper.getMainLooper()).postDelayed(
                            () -> Process.killProcess(Process.myPid()), 400);
                }
            }, filter, ControlActivity.PERMISSION, null,
                    Context.RECEIVER_EXPORTED);
        } catch (RuntimeException | LinkageError error) {
            RESTART_RECEIVER_REGISTERED.set(false);
            XposedBridge.log(error);
        }
    }

    private static boolean pageWallpaperReady(Context context) {
        LockWallpaper wallpaper = ensureWallpaper(context);
        return wallpaper != null && wallpaper.pageWallpaperReady();
    }

    private static String entryName(View view) {
        int id = view == null ? View.NO_ID : view.getId();
        if (id == View.NO_ID) {
            return "";
        }
        try {
            return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static boolean isBlurOverlay(View view) {
        if (view == null) {
            return false;
        }
        return view.getId() == BLUR_OVERLAY
                || "blur_overlay".equals(entryName(view))
                || "AppBarBlurOverlayView".equals(view.getClass().getSimpleName());
    }

    private static boolean isHeaderBar(View view) {
        if (view == null) {
            return false;
        }
        int id = view.getId();
        if (id == APP_BAR || id == TOOLBAR || HEADER_ENTRIES.contains(entryName(view))) {
            return true;
        }
        String simple = view.getClass().getSimpleName();
        return "COUIAppBarLayout".equals(simple) || "AppBarLayout".equals(simple)
                || "COUICollapsingToolbarLayout".equals(simple) || "CollapsingToolbarLayout".equals(simple)
                || "COUIToolbar".equals(simple) || "Toolbar".equals(simple);
    }

    private static boolean isSimSlotCard(View view) {
        if (view == null) {
            return false;
        }
        int id = view.getId();
        return id == SIM_SLOT_1 || id == SIM_SLOT_2 || SIM_SLOT_ENTRIES.contains(entryName(view));
    }

    private static boolean isTransparentContainer(View view) {
        if (view == null || CardAppearance.isCardListView(view)) {
            return false;
        }
        int id = view.getId();
        if (id == ACTION_BAR_ROOT || id == ANDROID_CONTENT || id == FRAGMENT_CONTAINER
                || id == COORDINATOR || id == DIVIDER_LINE || id == LIST_CONTAINER || id == RECYCLER) {
            return true;
        }
        String entry = entryName(view);
        if (TRANSPARENT_ENTRIES.contains(entry)) {
            return true;
        }
        String simple = view.getClass().getSimpleName();
        if ("CoordinatorLayout".equals(simple) || "FragmentContainerView".equals(simple)
                || "RecyclerView".equals(simple) || "COUIRecyclerView".equals(simple)
                || "COUIPercentWidthRecyclerView".equals(simple)
                || "NestedScrollView".equals(simple) || "ScrollView".equals(simple)) {
            return true;
        }
        // Catch full-width opaque light-grey/white page wrapper ViewGroups (including DecorView's
        // direct LinearLayout/FrameLayout wrappers above action_bar_root) on ColorOS phone settings.
        View root = view.getRootView();
        if (view instanceof ViewGroup && root != null && view != root
                && view.getWidth() >= root.getWidth() * 0.9f
                && view.getHeight() >= root.getHeight() * 0.35f) {
            ViewParent parent = view.getParent();
            boolean rootWrapper = parent == root
                    || (parent instanceof View p && p.getParent() == root);
            if (rootWrapper || DarkSurfaceColors.isLightNeutralBackground(view)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAppBarStatusBarView(View view) {
        return view instanceof ImageView && view.getId() == View.NO_ID
                && view.getParent() instanceof View parent && isHeaderBar(parent);
    }

    private static boolean drawHeaderBackdrop(Canvas canvas, View view, LockWallpaper wallpaper) {
        return wallpaper.drawInWindow(canvas, view, isNight(view.getResources()));
    }

    private static LockWallpaper ensureWallpaper(Context context) {
        LockWallpaper current = lockWallpaper;
        if (current == null) {
            Context app = context.getApplicationContext();
            current = new LockWallpaper(app != null ? app : context, false);
            lockWallpaper = current;
        }
        return current;
    }

    private static boolean isNight(android.content.res.Resources resources) {
        return ThemeBackgrounds.systemNight(resources);
    }

    private static View coordinator(View view) {
        for (View child = view; child != null; ) {
            ViewParent parent = child.getParent();
            if (child.getId() == COORDINATOR
                    || "CoordinatorLayout".equals(child.getClass().getSimpleName())) {
                if (parent instanceof View container
                        && (container.getId() == FRAGMENT_CONTAINER
                                || "fragment_container".equals(entryName(container))
                                || "FragmentContainerView".equals(container.getClass().getSimpleName())
                                || container.getId() == ANDROID_CONTENT)) {
                    return child;
                }
            }
            child = parent instanceof View ancestor ? ancestor : null;
        }
        return null;
    }

    private static boolean isCallSettingsActivity(Activity activity) {
        String name = activity.getClass().getName();
        if (name.startsWith("com.android.simsettings.")) {
            return true;
        }
        if (name.startsWith(PACKAGE + ".") || name.startsWith("com.oplus.phone.")
                || name.startsWith("com.oplus.telephony.")) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.contains("dial") || lower.contains("emergency") || lower.contains("incall")) {
                return false;
            }
            return lower.contains("setting") || lower.contains("preference")
                    || lower.contains("callfeatures") || lower.contains("mobilenetwork")
                    || lower.contains("siminfo") || lower.contains("callrecord")
                    || lower.contains("callbarring") || lower.contains("callforward");
        }
        return false;
    }

    private static boolean isCallSettings(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) {
                return isCallSettingsActivity(activity);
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
            if (isCallSettings(owner.getContext()) && ensureWallpaper(owner.getContext()).pageWallpaperReady()) {
                return;
            }
            super.draw(canvas);
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }
}
