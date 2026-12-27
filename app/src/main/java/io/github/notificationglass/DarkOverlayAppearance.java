package io.github.notificationglass;

import static io.github.notificationglass.DarkSurfaceColors.colorful;
import static io.github.notificationglass.DarkSurfaceColors.isLightNeutralBackground;
import static io.github.notificationglass.DarkSurfaceColors.isMonochromeDarkDrawable;
import static io.github.notificationglass.DarkSurfaceColors.isMonochromeDarkIcon;
import static io.github.notificationglass.DarkSurfaceColors.neutralText;
import static io.github.notificationglass.DarkSurfaceColors.solidTone;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.AnimationUtils;
import android.view.animation.PathInterpolator;
import android.webkit.WebView;
import android.widget.CheckedTextView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.Switch;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Predicate;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class DarkOverlayAppearance {
    private static final int PRIMARY = 0xFFFFFFFF;
    private static final int SECONDARY = 0xA6FFFFFF;
    private static final int DISABLED = 0x4DEAEDF2;
    private static final int CONTROL = 0x24FFFFFF;
    private static final int TOOLBAR_CIRCLE = 0x29EAEDF2;
    private static final int SWITCH_OFF = 0x4D1E2636;
    private static final String SEARCH_BACKGROUND = "com.coui.appcompat.searchview.SearchBarBackgroundView";
    private static final String SEARCH_BAR = "com.coui.appcompat.searchview.COUISearchBar";
    private static final String SEARCH_FUNCTION_BUTTON = "com.coui.appcompat.searchview.SearchBarFunctionButton";
    private static final String SEGMENT = "com.coui.appcompat.segmentbutton.COUISegmentButtonLayout";
    private static final String COUI_SWITCH = "com.coui.appcompat.couiswitch.COUISwitch";
    private static final Set<String> PANELS = Set.of("top_panel", "toppanel", "contentpanel", "content_panel",
            "buttonpanel", "button_panel", "custompanel", "custom_panel", "parentpanel", "parent_panel",
            "coui_panel_content_layout", "panel_container", "custom", "alert_dialog_list", "select_dialog_listview");
    private static final Set<String> ACTIONS = Set.of("action", "btn_update_space", "button1", "button2",
            "button3", "button4");
    private static final String[] SHEETS = {"design_bottom_sheet", "coui_panel_content_layout", "panel_container"};
    private static final String[] ALERTS = {"rootview", "parentpanel", "parent_panel", "coui_panel_content_layout", "panel_container"};
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final Set<Method> CLOUD_MATERIAL_DRAWS = new HashSet<>();
    private static final WeakHashMap<View, Overlay> DARK_OVERLAY_ROOTS = new WeakHashMap<>();
    private static final Paint WHITE_ICON_PAINT = new Paint();
    private static volatile LockWallpaper activeWallpaper;

    static {
        WHITE_ICON_PAINT.setColorFilter(new PorterDuffColorFilter(PRIMARY, PorterDuff.Mode.SRC_IN));
    }

    private final Predicate<View> pageActive;
    private final Predicate<View> controlsAllowed;
    private final boolean settingsActions;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconLayer = new Paint();
    private final RectF bounds = new RectF();
    private final Path shape = new Path();
    private Field couiButtonColor;
    private Method couiPaymentButton;
    private Field searchPath;
    private Field searchBounds;
    private final WeakHashMap<View, Boolean> searchMaterialDisabled = new WeakHashMap<>();
    private Field searchFunctionPath;
    private Field searchFunctionBounds;
    private final WeakHashMap<View, Boolean> searchFunctionMaterialDisabled = new WeakHashMap<>();

    private DarkOverlayAppearance(Predicate<View> pageActive, Predicate<View> controlsAllowed,
            boolean settingsActions) {
        this.pageActive = pageActive;
        this.controlsAllowed = controlsAllowed;
        this.settingsActions = settingsActions;
    }

    static void install(ClassLoader loader, Predicate<View> pageActive, Predicate<View> controlsAllowed,
            boolean settingsActions, Function<View, LockWallpaper> switchWallpaper) {
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }
        DarkOverlayAppearance appearance = new DarkOverlayAppearance(pageActive, controlsAllowed, settingsActions);
        appearance.installPopupHooks();
        appearance.installDrawHooks();
        appearance.installControlHooks(loader);
        appearance.installToolbarMaterialHook(loader);
        if (SubSettingsBackgrounds.isCloudPackage()) {
            appearance.installCloudMaterialHooks(loader);
        }
        appearance.installCouiButtonHooks(loader);
        appearance.installCouiSwitchHooks(loader, switchWallpaper);
        appearance.installCouiFastScrollerHook(loader, switchWallpaper);
    }

    static boolean isDarkOverlay(View view) {
        Overlay overlay = overlay(view);
        return overlay != null && isActive(overlay);
    }

    static boolean pageReady(LockWallpaper wallpaper, boolean settings) {
        if (wallpaper != null) {
            activeWallpaper = wallpaper;
        }
        return wallpaper != null
                && (settings ? wallpaper.settingsWallpaperReady() : wallpaper.pageWallpaperReady());
    }

    static boolean ready(LockWallpaper wallpaper, boolean settings) {
        if (wallpaper != null) {
            activeWallpaper = wallpaper;
        }
        return wallpaper != null && wallpaper.modificationsEnabled()
                && wallpaper.cardMode() != SurfaceOptions.DEFAULT;
    }

    private static boolean cardsActive() {
        LockWallpaper wallpaper = activeWallpaper;
        return wallpaper != null && wallpaper.modificationsEnabled()
                && wallpaper.cardMode() != SurfaceOptions.DEFAULT;
    }

    private static int themeOverlayColor(boolean popup) {
        LockWallpaper wallpaper = activeWallpaper;
        int accent = wallpaper != null ? wallpaper.surfaceColor() : RenderOptions.DEFAULT_COLOR;
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        if (hsv[1] >= 0.05f) {
            hsv[1] = Math.min(1f, Math.max(hsv[1] * 0.85f, 0.24f));
        }
        hsv[2] = Math.min(hsv[2] * 0.56f, 0.46f);
        int rgb = Color.HSVToColor(hsv) & 0x00FFFFFF;
        return (popup ? 0xDE000000 : 0xD9000000) | rgb;
    }

    private void installPopupHooks() {
        XC_MethodHook shown = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                PopupWindow popup = (PopupWindow) param.thisObject;
                View anchor = (View) param.args[0];
                View content = popup.getContentView();
                if (!popup.isShowing() && activeAnchor(anchor) && content != null
                        && (namedType(popup.getClass(), "PopupList", "PopupMenu")
                                || namedType(content.getClass(), "PopupList", "PopupMenu")
                                || isSecurityChartTip(content)
                                || findList(content, 8) != null) && !protectedContent(content)) {
                    param.setObjectExtra("menu", content);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.getObjectExtra("menu") instanceof View content
                        && ((PopupWindow) param.thisObject).isShowing()) {
                    View anchor = (View) param.args[0];
                    View root = content.getRootView();
                    if (root != anchor.getRootView()) {
                        register(root, anchor, resolvePopupPanel(content), param.thisObject, true, false);
                    }
                }
            }
        };
        hook(PopupWindow.class, "showAsDropDown", shown, View.class, int.class, int.class, int.class);
        hook(PopupWindow.class, "showAtLocation", shown, View.class, int.class, int.class, int.class);
    }

    private static boolean isSecurityChartTip(View content) {
        return SubSettingsBackgrounds.PKG_SECURITY.equals(content.getContext().getPackageName())
                && find(content, "tip_num") != null && find(content, "tip_protect") != null;
    }

    private void installDialogHook() {
        hook(Dialog.class, "show", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Dialog dialog = (Dialog) param.thisObject;
                if (param.hasThrowable() || !dialog.isShowing() || excludedWindow(dialog.getClass())) {
                    return;
                }
                Activity owner = dialog.getOwnerActivity();
                if (owner == null) {
                    owner = activity(dialog.getContext());
                }
                Window window = dialog.getWindow();
                View anchor = owner == null || owner.getWindow() == null ? null : owner.getWindow().peekDecorView();
                View root = window == null ? null : window.peekDecorView();
                if (root == null || root == anchor || !activeAnchor(anchor) || protectedContent(root)) {
                    return;
                }
                View sheet = find(root, "design_bottom_sheet");
                View alertRoot = find(root, "rootview");
                if (alertRoot != null && !namedType(alertRoot.getClass(), "AlertDialogRootLayout")) {
                    alertRoot = null;
                }
                boolean bottomSheet = alertRoot == null && (sheet != null || namedType(dialog.getClass(), "BottomSheet")
                        || (window.getAttributes().gravity & android.view.Gravity.VERTICAL_GRAVITY_MASK)
                                == android.view.Gravity.BOTTOM);
                View panel = alertRoot != null ? alertRoot
                        : sheet != null ? sheet : first(root, bottomSheet ? SHEETS : ALERTS);
                if (panel == null && (namedType(dialog.getClass(), "AlertDialog", "BottomSheetDialog")
                        || first(root, new String[] {"alerttitle", "alert_title", "buttonpanel", "button_panel"}) != null)) {
                    panel = root.findViewById(android.R.id.content);
                }
                if (panel != null) {
                    register(root, anchor, panel, window, false, bottomSheet);
                }
            }
        });
    }

    private boolean activeAnchor(View view) {
        if (view == null || !view.isAttachedToWindow()
                || SubSettingsBackgrounds.isAppListPackage(view.getContext().getPackageName())) {
            return false;
        }
        Overlay overlay = overlay(view);
        if (overlay != null) {
            return isActive(overlay);
        }
        return pageActive.test(view) && cardsActive();
    }

    private void register(View root, View anchor, View panel, Object window, boolean popup, boolean sheet) {
        Overlay parent = overlay(anchor);
        View owner = parent == null ? anchor.getRootView() : parent.owner.get();
        if (owner == null) {
            return;
        }
        Overlay overlay = new Overlay(owner, panel, popup, sheet, pageActive);
        synchronized (DARK_OVERLAY_ROOTS) {
            if (DARK_OVERLAY_ROOTS.containsKey(root)) {
                return;
            }
            DARK_OVERLAY_ROOTS.put(root, overlay);
        }
        View listView = popup ? overlay.list.get() : null;
        if (!popup || listView == null || listView == panel) {
            if (panel.willNotDraw()) {
                panel.setWillNotDraw(false);
            }
            if (panel.getBackground() == null) {
                panel.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
        }
        if (listView != null && listView != panel) {
            if (listView.willNotDraw()) {
                listView.setWillNotDraw(false);
            }
            if (listView.getBackground() == null) {
                listView.setBackground(new ColorDrawable(Color.TRANSPARENT));
            }
        }
        ViewTreeObserver observer = root.getViewTreeObserver();
        ArrayList<BlurOverride> blur = new ArrayList<>();
        ViewTreeObserver.OnGlobalLayoutListener contentChanged = () -> overlay.blocked = protectedContent(root);
        ViewTreeObserver.OnPreDrawListener syncBlur = () -> {
            boolean active = isActive(overlay);
            if (active != overlay.blurActive) {
                overlay.blurActive = active;
                if (!popup) {
                    if (active) {
                        disableBlur(window, blur);
                        disablePanelBlur(root, panel, blur);
                    } else {
                        restoreBlur(blur);
                    }
                }
                invalidateSubtree(root);
            }
            return true;
        };
        observer.addOnGlobalLayoutListener(contentChanged);
        observer.addOnPreDrawListener(syncBlur);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                view.removeOnAttachStateChangeListener(this);
                ViewTreeObserver current = observer.isAlive() ? observer : view.getViewTreeObserver();
                current.removeOnGlobalLayoutListener(contentChanged);
                current.removeOnPreDrawListener(syncBlur);
                restoreBlur(blur);
                synchronized (DARK_OVERLAY_ROOTS) {
                    DARK_OVERLAY_ROOTS.remove(view);
                }
            }
        });
        // Redraw already-recorded nested rows and text after the window has attached.
        invalidateSubtree(root);
    }

    private static boolean isActive(Overlay overlay) {
        View owner = overlay.owner.get();
        if (overlay.blocked || owner == null || !owner.isAttachedToWindow()) {
            return false;
        }
        return overlay.pageActive.test(owner) && cardsActive();
    }

    private static Overlay overlay(View view) {
        synchronized (DARK_OVERLAY_ROOTS) {
            return DARK_OVERLAY_ROOTS.get(view.getRootView());
        }
    }

    private void installDrawHooks() {
        hook(View.class, "drawBackground", new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (view.getWidth() <= 0 || view.getHeight() <= 0) {
                    return;
                }
                Canvas canvas = (Canvas) param.args[0];
                if (isType(view, SEARCH_BACKGROUND) && view.getBackground() != null && searchActive(view)) {
                    CardAppearance.syncNativeBackgroundBounds(view);
                    drawSearchPill(view, canvas);
                    param.setResult(null);
                    return;
                }
                if (isType(view, SEARCH_FUNCTION_BUTTON) && view.getBackground() != null && searchActive(view)) {
                    CardAppearance.syncNativeBackgroundBounds(view);
                    drawSearchFunctionPill(view, canvas);
                    param.setResult(null);
                    return;
                }
                Overlay overlay = overlay(view);
                if (overlay != null) {
                    if (isActive(overlay) && drawOverlayBackground(view, canvas, overlay)) {
                        CardAppearance.syncNativeBackgroundBounds(view);
                        param.setResult(null);
                    }
                    return;
                }
                if ((view.getBackground() != null || view instanceof ImageButton)
                        && controlAncestor(view) != null && controlsAllowed.test(view) && pageActive.test(view)
                        && drawControlBackground(view, canvas)) {
                    CardAppearance.syncNativeBackgroundBounds(view);
                    param.setResult(null);
                }
            }
        }, Canvas.class);
        deoptimize(View.class, "draw", Canvas.class);

        Field textColor = optionalField(TextView.class, "mCurTextColor");
        Field hintColor = optionalField(TextView.class, "mCurHintTextColor");
        hook(TextView.class, "onDraw", new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                TextView text = (TextView) param.thisObject;
                if (!foregroundActive(text)) {
                    return;
                }
                boolean appList = isAppListPage(text);
                if (text.getPaint().getShader() == null) {
                    int color = text.getCurrentTextColor();
                    if (textColor != null && neutralText(color, disabled(text))) {
                        param.setObjectExtra("overlayText", color);
                        Overlay overlay = overlay(text);
                        int target = disabled(text) ? DISABLED : (appList || overlay != null && !overlay.popup)
                                && (secondaryText(text) || appList && secondaryAppListText(text))
                                ? SECONDARY : PRIMARY;
                        textColor.setInt(text, target);
                    } else if (textColor != null && !disabled(text) && Color.alpha(color) >= 0x40) {
                        LockWallpaper follow = activeWallpaper;
                        if (follow != null && follow.cardMode() == SurfaceOptions.COLOR) {
                            SurfacePalette palette = follow.surfacePalette(
                                    ThemeBackgrounds.systemNight(text.getResources()));
                            if (SurfacePalette.contrastRatio(color, palette.cardComposite()) < 3.5) {
                                param.setObjectExtra("overlayText", color);
                                textColor.setInt(text, palette.textAccent());
                            }
                        }
                    }
                    int hint = text.getCurrentHintTextColor();
                    if (hintColor != null && neutralText(hint, false)) {
                        param.setObjectExtra("overlayHint", hint);
                        hintColor.setInt(text, text instanceof EditText ? 0x80FFFFFF : SECONDARY);
                    }
                }
                ColorStateList tint = text.getCompoundDrawableTintList();
                if ((!appList || controlAncestor(text) != null) && !colorful(tint, text)) {
                    for (Drawable icon : text.getCompoundDrawables()) {
                        tintForDraw(param, icon, disabled(text) ? DISABLED : PRIMARY);
                    }
                }

            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                TextView text = (TextView) param.thisObject;
                if (param.getObjectExtra("overlayText") instanceof Integer original) {
                    textColor.setInt(text, original);
                    text.getPaint().setColor(original);
                }
                if (param.getObjectExtra("overlayHint") instanceof Integer original) {
                    hintColor.setInt(text, original);
                }
                restoreIcons(param);
            }
        }, Canvas.class);
        XC_MethodHook check = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!foregroundActive(view) || view instanceof Switch) {
                    return;
                }
                if (view instanceof CompoundButton button && !colorful(button.getButtonTintList(), button)) {
                    tintForDraw(param, button.getButtonDrawable(), disabled(view) ? DISABLED : PRIMARY);
                } else if (view instanceof CheckedTextView checked && !colorful(checked.getCheckMarkTintList(), checked)) {
                    tintForDraw(param, checked.getCheckMarkDrawable(), disabled(view) ? DISABLED : PRIMARY);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                restoreIcons(param);
            }
        };
        hook(CompoundButton.class, "onDraw", check, Canvas.class);
        hook(CheckedTextView.class, "onDraw", check, Canvas.class);
        Field listDivider = optionalField(ListView.class, "mDivider");
        if (listDivider != null) {
            hook(ListView.class, "dispatchDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    ListView list = (ListView) param.thisObject;
                    Overlay overlay = overlay(list);
                    Drawable divider = list.getDivider();
                    if (overlay != null && isActive(overlay) && divider != null) {
                        param.setObjectExtra("overlayDivider", divider);
                        listDivider.set(list, new ColorDrawable(CONTROL));
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (param.getObjectExtra("overlayDivider") instanceof Drawable divider) {
                        listDivider.set(param.thisObject, divider);
                    }
                }
            }, Canvas.class);
        }
        hook(ImageView.class, "onDraw", new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                ImageView image = (ImageView) param.thisObject;
                if ((!isAppListPage(image) || isToolbarIcon(image) || isSearchActionIcon(image))
                        && foregroundActive(image) && isMonochromeDarkIcon(image)) {
                    whiteLayer(param, image, disabled(image) ? DISABLED : PRIMARY);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                restoreLayer(param);
            }
        }, Canvas.class);
    }

    private boolean drawOverlayBackground(View view, Canvas canvas, Overlay overlay) {
        View panel = overlay.panel.get();
        if (panel == null) {
            return false;
        }
        if (overlay.popup) {
            View list = overlay.list.get();
            boolean hasInnerList = list != null && list != panel;
            boolean hasFullInnerList = hasInnerList
                    && (list.getWidth() == 0
                            || (list.getWidth() >= panel.getWidth() - 8 && list.getHeight() >= panel.getHeight() - 8));
            if (view == panel) {
                if (hasInnerList) {
                    return isLightNeutralBackground(view);
                }
                drawCard(canvas, view, themeOverlayColor(true), 0, 18f, false);
                return true;
            }
            if (hasInnerList && view == list) {
                if (hasFullInnerList) {
                    int x = view.getScrollX();
                    int y = view.getScrollY();
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor(themeOverlayColor(true));
                    canvas.drawRect(x - 2, y - 2, x + view.getWidth() + 2, y + view.getHeight() + 2, fill);
                } else {
                    drawCard(canvas, view, themeOverlayColor(true), 0, 18f, false);
                }
                return true;
            }
        } else if (view == panel) {
            drawCard(canvas, view, themeOverlayColor(false), 0,
                    overlay.sheet ? 24f : 22f, overlay.sheet);
            return true;
        }
        if (view.getBackground() == null || isArtwork(view)) {
            return false;
        }
        String name = entry(view);
        if (view == view.getRootView() || isAncestor(view, panel)
                || overlay.popup && (view instanceof ListView || namedType(view.getClass(), "RecyclerView")
                        || view instanceof ViewGroup && isAncestor(view, overlay.list.get()))
                || PANELS.contains(name)) {
            return true;
        }
        if (!isAncestor(panel, view)) {
            return false;
        }
        if (view instanceof EditText && !colorful(view.getBackgroundTintList(), view)) {
            drawCard(canvas, view, 0x1FFFFFFF, CONTROL, 10f, false);
            return true;
        }
        if (name.contains("divider") && !colorful(view.getBackgroundTintList(), view)
                && (view.getHeight() <= 2f * density(view) || view.getWidth() <= 2f * density(view))) {
            drawCard(canvas, view, CONTROL, 0, 0, false);
            return true;
        }
        if (flatCouiButton(view)) {
            return true;
        }
        if (isLightNeutralBackground(view)) {
            if (view instanceof android.widget.Button && !(view instanceof CompoundButton)) {
                drawCard(canvas, view, controlFill(view), 0, 12f, false);
            } else if (view.isPressed() || view.isSelected()) {
                drawCard(canvas, view, controlFill(view), 0, 8f, false);
            }
            return true;
        }
        return false;
    }

    private boolean foregroundActive(View view) {
        Overlay overlay = overlay(view);
        if (overlay != null) {
            return isActive(overlay) && isAncestor(overlay.panel.get(), view) && !isArtwork(view);
        }
        if (view instanceof TextView && view.getParent() instanceof View bar
                && ResourceIds.matchesId(bar, "com.android.contacts", "tool_bar")
                && AppThemeBackgrounds.isBusinessWebPage(view)) {
            return pageActive.test(view);
        }
        if (isAppListPage(view)) {
            return controlsAllowed.test(view) && pageActive.test(view);
        }
        return controlAncestor(view) != null && controlsAllowed.test(view) && pageActive.test(view);
    }

    private static boolean isAppListPage(View view) {
        return SettingsPageBackgrounds.isAppListPage(view)
                || SubSettingsBackgrounds.isAppListPackage(view.getContext().getPackageName());
    }

    private static boolean isToolbarIcon(View view) {
        for (View node = parent(view); node != null; node = parent(node)) {
            if (CardAppearance.hasAppListBackground(node) || CardAppearance.isCardListView(node)
                    || namedType(node.getClass(), "RecyclerView", "ListView", "COUICardView")) {
                return false;
            }
        }
        return toolbarButton(view, entry(view));
    }

    private static boolean isSearchActionIcon(ImageView image) {
        if (!"app_icon".equals(entry(image))) {
            return false;
        }
        View parent = parent(image);
        return parent instanceof ViewGroup group && find(group, "all_result") != null;
    }

    private static boolean secondaryAppListText(TextView view) {
        String name = entry(view);
        return name.equals("summary") || name.endsWith("_summary") || name.equals("size")
                || name.endsWith("_size") || name.contains("empty")
                || name.contains("section") || name.contains("header") || name.contains("status")
                || name.equals("coui_statusText1");
    }

    private boolean drawControlBackground(View view, Canvas canvas) {
        String name = entry(view);
        if (SubSettingsBackgrounds.isCloudToolbarMaterialHost(view, name)
                || SubSettingsBackgrounds.isCloudFrostedButtonPart(view)) {
            return false;
        }
        if (flatCouiButton(view)) {
            return true;
        }
        if (isType(view, SEGMENT)) {
            return true;
        }
        if (isType(view, SEARCH_BAR) && isLightNeutralBackground(view)) {
            if (!containsType(view, SEARCH_BACKGROUND)) {
                drawCard(canvas, view, controlFill(view), 0, pillRadius(view), false);
            }
            return true;
        }
        if (toolbarButton(view, name)) {
            Drawable background = view.getBackground();
            if (background != null && !namedType(background.getClass(), "COUISpotLight")
                    && !isLightNeutralBackground(view)) {
                return false;
            }
            drawCard(canvas, view, view.isPressed() ? 0x38FFFFFF : TOOLBAR_CIRCLE, 0, pillRadius(view), false);
            return true;
        }
        View control = controlAncestor(view);
        if (control != null && isLightNeutralBackground(view)) {
            if (view == control && settingsActions && ACTIONS.contains(name)) {
                drawCard(canvas, view, controlFill(view), 0, 14f, false);
            }
            return true;
        }
        return false;
    }

    private View controlAncestor(View view) {
        for (View node = view; node != null; node = parent(node)) {
            if (isType(node, SEARCH_BACKGROUND) || isType(node, SEARCH_BAR)
                    || isType(node, SEARCH_FUNCTION_BUTTON) || isType(node, SEGMENT)
                    || toolbarButton(node, entry(node)) || (settingsActions && ACTIONS.contains(entry(node)))) {
                return node;
            }
            if (CardAppearance.isCardListView(node) || node == node.getRootView()) {
                break;
            }
        }
        return null;
    }

    private void installControlHooks(ClassLoader loader) {
        installSearchBarMaterialHooks(loader);
        installSearchFunctionButtonHooks(loader);
        installOnDraw(loader, SEARCH_BACKGROUND, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (searchActive(view)) {
                    if (view.getBackground() == null) {
                        drawSearchPill(view, (Canvas) param.args[0]);
                    }
                    param.setResult(null);
                }
            }
        });
        installOnDraw(loader, SEGMENT, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof ViewGroup group && controlsAllowed.test(group) && pageActive.test(group)) {
                    Canvas canvas = (Canvas) param.args[0];
                    drawCard(canvas, group, 0x1AFFFFFF, 0, pillRadius(group), false);
                    int selected = selectedSegment(group);
                    View child = group.getChildAt(selected);
                    if (child != null) {
                        float pad = 3f * density(group);
                        float left = Math.max(pad, child.getLeft()) + group.getScrollX();
                        float right = Math.min(group.getWidth() - pad, child.getRight()) + group.getScrollX();
                        float top = group.getScrollY() + pad;
                        float bottom = group.getScrollY() + group.getHeight() - pad;
                        if (right > left && bottom > top) {
                            fill.setColor(0x38FFFFFF);
                            canvas.drawRoundRect(left, top, right, bottom, (bottom - top) / 2, (bottom - top) / 2, fill);
                        }
                    }
                    param.setResult(null);
                }
            }
        });
        installOnDraw(loader, "com.coui.appcompat.progressbar.COUICompProgressIndicator", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                if (!isType(view, "com.coui.appcompat.progressbar.COUICompProgressIndicator")) {
                    return;
                }
                Overlay overlay = overlay(view);
                if (overlay == null ? pageActive.test(view) : isActive(overlay)) {
                    whiteLayer(param, view, PRIMARY);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                restoreLayer(param);
            }
        });
    }

    private boolean searchActive(View view) {
        return controlsAllowed.test(view) && pageActive.test(view);
    }

    private void drawSearchPill(View view, Canvas canvas) {
        LockWallpaper wallpaper = activeWallpaper;
        if (wallpaper != null) {
            wallpaper.observeView(view);
        }
        fill.setColor(view.isPressed() ? 0x760B101C : 0x660B101C);
        try {
            // COUI updates this path before View.draw, including pill expansion and RTL.
            if (searchPath != null && searchPath.get(view) instanceof Path path) {
                if (!path.isEmpty()) {
                    canvas.drawPath(path, fill);
                }
                return;
            }
            if (searchBounds != null && searchBounds.get(view) instanceof RectF nativeBounds) {
                if (!nativeBounds.isEmpty()) {
                    float radius = nativeBounds.height() / 2f;
                    canvas.drawRoundRect(nativeBounds, radius, radius, fill);
                }
                return;
            }
        } catch (IllegalAccessException ignored) {
        }
        drawCard(canvas, view, fill.getColor(), 0, pillRadius(view), false);
    }

    private void installSearchBarMaterialHooks(ClassLoader loader) {
        try {
            Class<?> type = GlassModule.load(loader, SEARCH_BACKGROUND);
            searchPath = quietField(type, "mSmoothRoundPath");
            searchBounds = quietField(type, "mBackgroundBounds");
            Method apply = optionalMethod(type, "applyFrameworkMaterialSurface");
            if (apply == null) {
                return;
            }
            // Leave COUI's blur flags and clipping logic intact. Substitute only the platform effects.
            Class<?> material = GlassModule.load(loader, "com.coui.appcompat.COUIMaterialEffect");
            disableSearchEffect(loader, type, material, "Blur");
            disableSearchEffect(loader, type, material, "Stroke");
            hook(type, apply.getName(), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable()) {
                        View view = (View) param.thisObject;
                        if (searchActive(view)) {
                            searchMaterialDisabled.put(view, true);
                        } else {
                            searchMaterialDisabled.remove(view);
                        }
                    }
                }
            });
            Field inlineFill = quietField(type, "mBackgroundPaint");
            Field inlineFillEnabled = quietField(type, "mNoMaterialInContent");
            hook(type, "draw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    View view = (View) param.thisObject;
                    boolean active = searchActive(view);
                    if (active != searchMaterialDisabled.containsKey(view)) {
                        apply.invoke(view);
                    }
                    if (active && inlineFillEnabled != null && inlineFillEnabled.getBoolean(view)
                            && inlineFill != null && inlineFill.get(view) instanceof Paint paint) {
                        param.setObjectExtra("searchFill", paint);
                        param.setObjectExtra("searchFillAlpha", paint.getAlpha());
                        paint.setAlpha(0);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra("searchFill") instanceof Paint paint) {
                        paint.setAlpha((int) param.getObjectExtra("searchFillAlpha"));
                    }
                }
            }, Canvas.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private void installSearchFunctionButtonHooks(ClassLoader loader) {
        try {
            Class<?> type;
            try {
                type = GlassModule.load(loader, SEARCH_FUNCTION_BUTTON);
            } catch (ClassNotFoundException ignored) {
                return;
            }
            searchFunctionPath = quietField(type, "mSmoothRoundPath");
            searchFunctionBounds = quietField(type, "mSmoothRoundRectF");
            Class<?> material = GlassModule.load(loader, "com.coui.appcompat.COUIMaterialEffect");
            disableSearchEffect(loader, type, material, "Blur");
            disableSearchEffect(loader, type, material, "Stroke");
            for (Method method : type.getDeclaredMethods()) {
                if ("drawNoBlurShadowEdge".equals(method.getName())) {
                    GlassModule.addHook(new ArrayList<>(), method, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (searchActive((View) param.thisObject)) {
                                param.setResult(null);
                            }
                        }
                    });
                }
            }
            Method refresh = optionalMethod(type, "refreshInstantSearchMaterialSurface");
            if (refresh != null) {
                GlassModule.addHook(new ArrayList<>(), refresh, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!param.hasThrowable()) {
                            View view = (View) param.thisObject;
                            if (searchActive(view)) {
                                searchFunctionMaterialDisabled.put(view, true);
                            } else {
                                searchFunctionMaterialDisabled.remove(view);
                            }
                        }
                    }
                });
                hook(type, "draw", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                        View view = (View) param.thisObject;
                        boolean active = searchActive(view);
                        if (active != searchFunctionMaterialDisabled.containsKey(view)) {
                            refresh.invoke(view);
                        }
                    }
                }, Canvas.class);
            }
            hook(type, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (searchActive(view) && view.getBackground() == null) {
                        drawSearchFunctionPill(view, (Canvas) param.args[0]);
                    }
                }
            }, Canvas.class);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private void drawSearchFunctionPill(View view, Canvas canvas) {
        LockWallpaper wallpaper = activeWallpaper;
        if (wallpaper != null) {
            wallpaper.observeView(view);
        }
        fill.setColor(view.isPressed() ? 0x760B101C : 0x660B101C);
        try {
            if (searchFunctionPath != null && searchFunctionPath.get(view) instanceof Path path) {
                if (!path.isEmpty()) {
                    canvas.drawPath(path, fill);
                    return;
                }
            }
            if (searchFunctionBounds != null && searchFunctionBounds.get(view) instanceof RectF nativeBounds
                    && !nativeBounds.isEmpty()) {
                float radius = nativeBounds.height() / 2f;
                canvas.drawRoundRect(nativeBounds, radius, radius, fill);
                return;
            }
        } catch (IllegalAccessException ignored) {
        }
        drawCard(canvas, view, fill.getColor(), 0, pillRadius(view), false);
    }

    private void disableSearchEffect(ClassLoader loader, Class<?> search, Class<?> material, String effect)
            throws ReflectiveOperationException {
        Class<?> effectType = GlassModule.load(loader, "com.coui.appcompat.COUIMaterial" + effect
                + "Effect$" + effect + "EffectType");
        Object disabled = GlassModule.field(effectType, "TYPE_NO_EFFECT").get(null);
        hook(material, "setView" + effect + "Effect", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args[0] instanceof View view && search.isInstance(view) && searchActive(view)) {
                    param.args[1] = disabled;
                }
            }
        }, View.class, effectType);
    }

    private void installCouiSwitchHooks(ClassLoader loader, Function<View, LockWallpaper> wallpaperForSwitch) {
        try {
            Class<?> type = GlassModule.load(loader, COUI_SWITCH);
            Method getTrack = optionalMethod(type, "getTrackDrawable");
            ThemedSwitchStyle themed = ThemedSwitchStyle.install(type, wallpaperForSwitch);
            ThreadLocal<SwitchTrackDraw> drawing = new ThreadLocal<>();
            Map<Class<?>, Method> hookedDraws = new HashMap<>();
            XC_MethodHook colorTrack = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    SwitchTrackDraw draw = drawing.get();
                    if (draw == null || param.args[0] != draw.canvas()
                            || param.thisObject != draw.track()) {
                        return;
                    }
                    Rect rect = ((Drawable) param.thisObject).getBounds();
                    if (!rect.isEmpty()) {
                        param.setObjectExtra("switchTrackLayer", draw.canvas().saveLayer(
                                rect.left, rect.top, rect.right, rect.bottom, draw.paint()));
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra("switchTrackLayer") instanceof Integer layer) {
                        ((Canvas) param.args[0]).restoreToCount(layer);
                    }
                }
            };
            hook(type, "onDraw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                    CompoundButton button = (CompoundButton) param.thisObject;
                    LockWallpaper wallpaper = wallpaperForSwitch.apply(button);
                    if (wallpaper == null) {
                        return;
                    }
                    wallpaper.observeView(button);
                    boolean active = switchStyleEnabled(wallpaper);
                    if (themed != null && themed.appliesTo(button)) {
                        themed.syncLayout(button, active);
                        return;
                    }
                    if (!active || !button.isChecked() || getTrack == null
                            || !(getTrack.invoke(button) instanceof Drawable track)) {
                        return;
                    }
                    watchSwitchTrack(track, hookedDraws, colorTrack);
                    // SRC_IN preserves the native track alpha, including the disabled-state tint.
                    Paint paint = new Paint();
                    paint.setColorFilter(new PorterDuffColorFilter(switchCheckedColor(wallpaper), PorterDuff.Mode.SRC_IN));
                    param.setObjectExtra("previousSwitchDraw", drawing.get());
                    param.setObjectExtra("switchDrawActive", true);
                    drawing.set(new SwitchTrackDraw((Canvas) param.args[0], track, paint));
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra("switchDrawActive") != null) {
                        if (param.getObjectExtra("previousSwitchDraw") instanceof SwitchTrackDraw previous) {
                            drawing.set(previous);
                        } else {
                            drawing.remove();
                        }
                    }
                }
            }, Canvas.class);
            Method superDraw = optionalMethod(type.getSuperclass(), "onDraw", Canvas.class);
            if (superDraw != null) {
                GlassModule.deoptimizeIfAvailable(superDraw);
            }
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void watchSwitchTrack(Drawable track, Map<Class<?>, Method> hookedDraws, XC_MethodHook colorTrack) {
        if (track == null) {
            return;
        }
        Class<?> type = track.getClass();
        synchronized (hookedDraws) {
            if (hookedDraws.containsKey(type)) {
                return;
            }
            Method draw = optionalMethod(type, "draw", Canvas.class);
            if (draw != null && !Modifier.isAbstract(draw.getModifiers()) && !hookedDraws.containsValue(draw)) {
                GlassModule.addHook(new ArrayList<>(), draw, colorTrack);
            }
            hookedDraws.put(type, draw);
        }
    }

    private static boolean switchStyleEnabled(LockWallpaper wallpaper) {
        return wallpaper != null && wallpaper.modificationsEnabled() && wallpaper.cardMode() != SurfaceOptions.DEFAULT;
    }

    private static int switchCheckedColor(LockWallpaper wallpaper) {
        float[] hsv = new float[3];
        Color.colorToHSV(0xFF000000 | wallpaper.surfaceColor(), hsv);
        if (hsv[1] > 0.08f) {
            hsv[1] = Math.max(hsv[1], 0.45f);
        }
        hsv[2] = Math.max(hsv[2], 0.78f);
        return Color.HSVToColor(hsv);
    }

    private void installCouiFastScrollerHook(ClassLoader loader, Function<View, LockWallpaper> wallpaperForSwitch) {
        try {
            Class<?> scroller = GlassModule.load(loader, "androidx.recyclerview.widget.COUIFastScroller");
            Method onDrawOver = null;
            for (Method candidate : scroller.getDeclaredMethods()) {
                if ("onDrawOver".equals(candidate.getName()) && candidate.getParameterCount() == 3) {
                    candidate.setAccessible(true);
                    onDrawOver = candidate;
                    break;
                }
            }
            if (onDrawOver == null) {
                return;
            }
            ArrayList<Field> textPaints = new ArrayList<>();
            for (Class<?> type = scroller; type != null && type != Object.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    Class<?> fieldType = field.getType();
                    String lower = field.getName().toLowerCase(Locale.ROOT);
                    if (android.text.TextPaint.class.isAssignableFrom(fieldType)
                            || (Paint.class.isAssignableFrom(fieldType)
                                    && (lower.contains("text") || lower.contains("message")))) {
                        field.setAccessible(true);
                        textPaints.add(field);
                    }
                }
            }
            if (textPaints.isEmpty()) {
                return;
            }
            GlassModule.addHook(new ArrayList<>(), onDrawOver, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!(param.args[1] instanceof View host)) {
                        return;
                    }
                    LockWallpaper follow = wallpaperForSwitch.apply(host);
                    if (!pageReady(follow, false)) {
                        return;
                    }
                    follow.observeView(host);
                    int[] saved = new int[textPaints.size()];
                    boolean modified = false;
                    for (int i = 0; i < textPaints.size(); i++) {
                        try {
                            if (textPaints.get(i).get(param.thisObject) instanceof Paint p) {
                                saved[i] = p.getColor();
                                p.setColor(PRIMARY);
                                modified = true;
                            }
                        } catch (IllegalAccessException ignored) {
                        }
                    }
                    if (modified) {
                        param.setObjectExtra("fastScrollerColors", saved);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra("fastScrollerColors") instanceof int[] saved) {
                        for (int i = 0; i < textPaints.size(); i++) {
                            try {
                                if (textPaints.get(i).get(param.thisObject) instanceof Paint p) {
                                    p.setColor(saved[i]);
                                }
                            } catch (IllegalAccessException ignored) {
                            }
                        }
                    }
                }
            });
        } catch (ClassNotFoundException | RuntimeException | LinkageError ignored) {
        }
    }

    private record SwitchTrackDraw(Canvas canvas, Drawable track, Paint paint) {}

    private static final class ThemedSwitchStyle {
        private final Field themed;
        private final Field padding;
        private final Field thumbSize;
        private final Field thumbInset;
        private final Field loading;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ArgbEvaluator colors = new ArgbEvaluator();
        private final PathInterpolator easing = new PathInterpolator(0.2f, 0f, 0f, 1f);
        private final WeakHashMap<CompoundButton, ThumbMotion> motions = new WeakHashMap<>();
        private final WeakHashMap<CompoundButton, Boolean> measured = new WeakHashMap<>();

        private ThemedSwitchStyle(Class<?> type, Field themed, boolean obfuscated) {
            this.themed = themed;
            padding = quietField(type, obfuscated ? "O0" : "mPadding");
            thumbSize = quietField(type, obfuscated ? "L0" : "mOuterCircleWidth");
            thumbInset = quietField(type, obfuscated ? "N0" : "mCirclePadding");
            loading = quietField(type, obfuscated ? "f0" : "mIsLoading");
        }

        static ThemedSwitchStyle install(Class<?> type, Function<View, LockWallpaper> wallpaperForSwitch) {
            Field themed = quietField(type, "mIsThemedEnabled");
            boolean obfuscated = themed == null;
            Method draw = optionalMethod(type, obfuscated ? "S" : "drawThemedBackground", Canvas.class);
            if (obfuscated && draw != null && draw.getDeclaringClass() == type) {
                // The R8 COUI variant in Security Permission takes the themed branch on H0.
                themed = quietField(type, "H0");
            }
            if (themed == null || themed.getType() != boolean.class || draw == null
                    || draw.getDeclaringClass() != type || draw.getReturnType() != void.class) {
                return null;
            }
            ThemedSwitchStyle style = new ThemedSwitchStyle(type, themed, obfuscated);
            Method setMeasuredDimension = optionalMethod(View.class, "setMeasuredDimension", int.class, int.class);
            if (setMeasuredDimension != null) {
                hook(type, "onMeasure", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                        CompoundButton button = (CompoundButton) param.thisObject;
                        if (param.hasThrowable() || !style.appliesTo(button)) {
                            return;
                        }
                        boolean active = switchStyleEnabled(wallpaperForSwitch.apply(button));
                        if (active) {
                            int inset = style.dimension(button, style.padding, 0);
                            Resources resources = button.getResources();
                            int id = resources.getIdentifier("bar_width", "dimen", button.getContext().getPackageName());
                            int width = (id == 0 ? Math.round(44f * density(button))
                                    : resources.getDimensionPixelSize(id)) + 2 * inset;
                            int widthSpec = (int) param.args[0];
                            if (View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED) {
                                width = Math.min(width, View.MeasureSpec.getSize(widthSpec));
                            }
                            if (width > button.getMeasuredWidth()) {
                                setMeasuredDimension.invoke(button, width, button.getMeasuredHeightAndState());
                            }
                        }
                        style.measured.put(button, active);
                    }
                }, int.class, int.class);
            }
            hook(type, draw.getName(), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    CompoundButton button = (CompoundButton) param.thisObject;
                    LockWallpaper wallpaper = wallpaperForSwitch.apply(button);
                    if (switchStyleEnabled(wallpaper) && style.appliesTo(button)
                            && style.draw(button, (Canvas) param.args[0], wallpaper)) {
                        param.setResult(null);
                    }
                }
            }, Canvas.class);
            return style;
        }

        boolean appliesTo(CompoundButton button) throws IllegalAccessException {
            return themed.getBoolean(button);
        }

        void syncLayout(CompoundButton button, boolean active) {
            Boolean previous = measured.get(button);
            if (previous != null && previous != active) {
                button.requestLayout();
            }
            if (!active) {
                motions.remove(button);
            }
        }

        private boolean draw(CompoundButton button, Canvas canvas, LockWallpaper wallpaper)
                throws IllegalAccessException {
            int inset = dimension(button, padding, 0);
            float right = button.getWidth() - inset;
            float bottom = button.getHeight() - inset;
            float width = right - inset;
            float height = bottom - inset;
            if (width <= 0 || height <= 0) {
                return false;
            }
            float progress = thumbProgress(button);
            paint.setColor((int) colors.evaluate(progress, SWITCH_OFF, switchCheckedColor(wallpaper)));
            if (!button.isEnabled()) {
                paint.setAlpha(Math.round(paint.getAlpha() * 0.5f));
            }
            canvas.drawRoundRect(inset, inset, right, bottom, height / 2f, height / 2f, paint);
            if (loading == null || !loading.getBoolean(button)) {
                int diameter = dimension(button, thumbSize, 18);
                if (diameter <= 0) {
                    diameter = Math.round(18f * density(button));
                }
                float radius = Math.min(Math.min(width, height), diameter) / 2f;
                float edge = Math.min(width / 2f, dimension(button, thumbInset, 3) + radius);
                float position = button.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 1f - progress : progress;
                paint.setColor(button.isEnabled() ? Color.WHITE : 0x80FFFFFF);
                canvas.drawCircle(inset + edge + (width - 2f * edge) * position, (inset + bottom) / 2f, radius, paint);
            }
            return true;
        }

        private float thumbProgress(CompoundButton button) {
            float target = button.isChecked() ? 1f : 0f;
            long now = AnimationUtils.currentAnimationTimeMillis();
            ThumbMotion motion = motions.computeIfAbsent(button, key -> new ThumbMotion(target));
            float progress = motion.progress(now, easing);
            if (motion.target != target) {
                motion.start = progress;
                motion.target = target;
                motion.started = now;
                motion.duration = Math.round(180 * ValueAnimator.getDurationScale());
                progress = motion.progress(now, easing);
            }
            if (progress != target) {
                button.postInvalidateOnAnimation();
            }
            return progress;
        }

        private int dimension(View view, Field field, int fallbackDp) throws IllegalAccessException {
            return field == null || field.getType() != int.class
                    ? Math.round(fallbackDp * density(view)) : field.getInt(view);
        }
    }

    private static final class ThumbMotion {
        private float start;
        private float target;
        private long started;
        private int duration;

        ThumbMotion(float position) {
            start = target = position;
        }

        float progress(long now, PathInterpolator easing) {
            if (duration <= 0 || now - started >= duration) {
                return target;
            }
            float time = (now - started) / (float) duration;
            return start + (target - start) * easing.getInterpolation(time);
        }
    }

    private void installCouiButtonHooks(ClassLoader loader) {
        try {
            Class<?> type = GlassModule.load(loader, "com.coui.appcompat.button.COUIButton");
            Field color = GlassModule.field(type, "mDrawableColor");
            Method onDraw = GlassModule.exact(type, "onDraw", Canvas.class);
            couiButtonColor = color;
            couiPaymentButton = optionalMethod(type, "isAiPaymentButton");
            XC_MethodHook skipMaterial = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (flatCouiButton(view)
                            || cloudMaterialHost(view) && pageActive.test(view)) {
                        param.setResult(((Method) param.method).getReturnType() == boolean.class ? false : null);
                    }
                }
            };
            for (String name : new String[] {"drawButtonBackground", "drawMaskAndStroke"}) {
                if (optionalMethod(type, name, Canvas.class) != null) {
                    hook(type, name, skipMaterial, Canvas.class);
                }
            }
            for (String name : new String[] {"isSpotlightEffectEnabled", "isDrawableShadowEdgeEnabled"}) {
                if (optionalMethod(type, name) != null) {
                    hook(type, name, skipMaterial);
                }
            }
            hook(type, onDraw.getName(), new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View button = (View) param.thisObject;
                    if (!cloudMaterialHost(button) && flatCouiButton(button)) {
                        boolean toolbar = toolbarButton(button, entry(button));
                        int color = toolbar && !button.isPressed() ? TOOLBAR_CIRCLE : controlFill(button);
                        drawCard((Canvas) param.args[0], button, color, 0, toolbar ? pillRadius(button) : 14f, false);
                    }
                }
            }, Canvas.class);
            deoptimize(type, "draw", Canvas.class);
        } catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException ignored) {
        } catch (RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private boolean flatCouiButton(View view) {
        if (couiButtonColor == null || !couiButtonColor.getDeclaringClass().isInstance(view)
                || !view.isAttachedToWindow() || !foregroundActive(view) || colorful(view.getBackgroundTintList(), view)) {
            return false;
        }
        try {
            return solidTone(couiButtonColor.getInt(view)) == 1
                    && (couiPaymentButton == null || !Boolean.TRUE.equals(couiPaymentButton.invoke(view)));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    private void installToolbarMaterialHook(ClassLoader loader) {
        try {
            Class<?> type = GlassModule.load(loader, "com.coui.appcompat.toolbar.ToolbarMaterialEffectDelegate");
            Field host = GlassModule.field(type, "mView");
            Field spotlight = GlassModule.field(type, "mSpotLight");
            Class<?> drawable = spotlight.getType();
            WeakHashMap<Drawable, WeakReference<View>> owners = new WeakHashMap<>();
            hook(type, "initSpotLight", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (!param.hasThrowable() && host.get(param.thisObject) instanceof View view
                            && spotlight.get(param.thisObject) instanceof Drawable effect) {
                        synchronized (owners) {
                            owners.put(effect, new WeakReference<>(view));
                        }
                    }
                }
            });
            hook(drawable, "draw", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view;
                    synchronized (owners) {
                        WeakReference<View> owner = owners.get(param.thisObject);
                        view = owner == null ? null : owner.get();
                    }
                    if (view != null && pageActive.test(view)
                            && (cloudMaterialHost(view)
                                || toolbarButton(view, entry(view)) && controlsAllowed.test(view))) {
                        param.setResult(null);
                    }
                }
            }, Canvas.class);
        } catch (ClassNotFoundException | NoSuchFieldException ignored) {
        } catch (RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private void installCloudMaterialHooks(ClassLoader loader) {
        WeakHashMap<View, Boolean> nativeBackgroundBlur = new WeakHashMap<>();
        hook(View.class, "drawBackground", new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View view = (View) param.thisObject;
                boolean active = cloudMaterialHost(view) && pageActive.test(view);
                if (active == nativeBackgroundBlur.containsKey(view)) {
                    return;
                }
                Method write = optionalMethod(view.getClass(), "setUseBackgroundBlur", boolean.class);
                if (active) {
                    Method read = optionalMethod(view.getClass(), "isUseBackgroundBlur");
                    boolean enabled = write != null && read != null && Boolean.TRUE.equals(read.invoke(view));
                    if (enabled) {
                        write.invoke(view, false);
                    }
                    nativeBackgroundBlur.put(view, enabled);
                } else if (Boolean.TRUE.equals(nativeBackgroundBlur.remove(view)) && write != null) {
                    write.invoke(view, true);
                }
            }
        }, Canvas.class);
        try {
            Class<?> material = GlassModule.load(loader, "com.coui.appcompat.COUIMaterialEffect");
            for (String effect : new String[] {"Blur", "Stroke"}) {
                try {
                    Class<?> effectType = GlassModule.load(loader, "com.coui.appcompat.COUIMaterial" + effect
                            + "Effect$" + effect + "EffectType");
                    Object none = GlassModule.field(effectType, "TYPE_NO_EFFECT").get(null);
                    Method setter = cloudEffectSetter(material, effectType, effect);
                    WeakHashMap<View, Object> nativeTypes = new WeakHashMap<>();
                    WeakHashMap<View, Boolean> disabled = new WeakHashMap<>();
                    GlassModule.addHook(new ArrayList<>(), setter, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                             if (param.args[0] instanceof View view) {
                                nativeTypes.put(view, param.args[1]);
                                 if (cloudMaterialHost(view) && pageActive.test(view)) {
                                    disabled.put(view, true);
                                    param.args[1] = none;
                                } else {
                                    disabled.remove(view);
                                }
                            }
                        }
                    });
                    GlassModule.deoptimizeIfAvailable(setter);
                    hook(View.class, "drawBackground", new XC_MethodHook(XC_MethodHook.PRIORITY_HIGHEST) {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                            View view = (View) param.thisObject;
                            if (!nativeTypes.containsKey(view)) {
                                return;
                            }
                            boolean active = cloudMaterialHost(view) && pageActive.test(view);
                            if (active != disabled.containsKey(view)) {
                                XposedBridge.invokeOriginalMethod(setter, null,
                                        new Object[] {view, active ? none : nativeTypes.get(view)});
                                if (active) {
                                    disabled.put(view, true);
                                } else {
                                    disabled.remove(view);
                                }
                            }
                        }
                    }, Canvas.class);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                    XposedBridge.log(unavailable);
                }
            }
        } catch (ClassNotFoundException ignored) {
        }
    }

    private static Method cloudEffectSetter(Class<?> material, Class<?> effectType, String effect)
            throws NoSuchMethodException {
        try {
            return GlassModule.exact(material, "setView" + effect + "Effect", View.class, effectType);
        } catch (NoSuchMethodException renamed) {
            Method match = null;
            for (Method method : material.getDeclaredMethods()) {
                if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == void.class
                        && method.getParameterCount() == 2 && method.getParameterTypes()[0] == View.class
                        && method.getParameterTypes()[1] == effectType) {
                    if (match != null) {
                        throw renamed;
                    }
                    match = method;
                }
            }
            if (match == null) {
                throw renamed;
            }
            match.setAccessible(true);
            return match;
        }
    }

    static void prepareCloudMaterialDraw(View view) {
        for (String name : new String[] {"draw", "onDraw", "onDrawForeground"}) {
            if (name.equals("onDraw") && (!(view instanceof ViewGroup)
                    || !(SubSettingsBackgrounds.isCloudTopTipsSurface(view)
                        || SubSettingsBackgrounds.isCloudToolbarMaterialHost(view, entry(view))))) {
                continue;
            }
            Method draw = optionalMethod(view.getClass(), name, Canvas.class);
            if (draw == null || name.equals("draw") && draw.getDeclaringClass() == View.class
                    || !CLOUD_MATERIAL_DRAWS.add(draw)) {
                continue;
            }
            try {
                Method frameworkDraw = GlassModule.exact(View.class, "draw", Canvas.class);
                GlassModule.addHook(new ArrayList<>(), draw, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        View host = (View) param.thisObject;
                        if (!SubSettingsBackgrounds.cloudSurfaceActive(host)
                                || !(SubSettingsBackgrounds.isCloudTopTipsSurface(host)
                                    || SubSettingsBackgrounds.isCloudToolbarMaterialHost(host, entry(host)))
                                || name.equals("onDraw") && !(host instanceof ViewGroup)) {
                            return;
                        }
                        if (name.equals("draw")) {
                            // Keep framework background, content and children while bypassing COUI's material pass.
                            XposedBridge.invokeOriginalMethod(frameworkDraw, host, param.args);
                        }
                        param.setResult(null);
                    }
                });
                GlassModule.deoptimizeIfAvailable(draw);
            } catch (NoSuchMethodException | RuntimeException | LinkageError unavailable) {
                CLOUD_MATERIAL_DRAWS.remove(draw);
                XposedBridge.log(unavailable);
            }
        }
    }

    private static boolean cloudMaterialHost(View view) {
        return SubSettingsBackgrounds.isCloudPackage()
                && (SubSettingsBackgrounds.isCloudToolbarMaterialHost(view, entry(view))
                    || SubSettingsBackgrounds.isCloudTopTipsSurface(view)
                    || SubSettingsBackgrounds.isCloudFrostedButtonPart(view));
    }

    private static int selectedSegment(ViewGroup group) {
        Object position = invoke(group, "getSelectedSegmentPosition");
        if (position instanceof Integer index && index >= 0) {
            return index;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).isSelected()) {
                return i;
            }
        }
        return -1;
    }

    private static boolean toolbarButton(View view, String name) {
        if (!(view instanceof ImageView || view instanceof TextView)
                || !(view instanceof ImageButton || name.contains("back") || name.contains("overflow")
                        || name.startsWith("action_") || name.startsWith("menu_")
                        || namedType(view.getClass(), "OverflowMenuButton"))) {
            return false;
        }
        for (View node = parent(view); node != null; node = parent(node)) {
            String id = entry(node);
            if (id.equals("toolbar") || id.equals("action_bar") || id.equals("coui_toolbar_more_view")
                    || namedType(node.getClass(), "Toolbar", "ActionMenuView")) {
                return true;
            }
        }
        return false;
    }

    private static boolean secondaryText(TextView view) {
        String name = entry(view);
        return name.contains("summary") || name.contains("subtitle")
                || name.contains("description") || view.getId() == android.R.id.summary;
    }

    private static int controlFill(View view) {
        return view.isPressed() ? 0x38FFFFFF : CONTROL;
    }

    private void drawCard(Canvas canvas, View view, int color, int stroke, float radiusDp, boolean topOnly) {
        int x = view.getScrollX();
        int y = view.getScrollY();
        float density = density(view);
        float inset = stroke == 0 ? 0 : density / 2;
        float radius = radiusDp * density;
        bounds.set(x + inset, y + inset, x + view.getWidth() - inset, y + view.getHeight() - inset);
        if (bounds.isEmpty()) {
            return;
        }
        shape.reset();
        if (topOnly) {
            shape.addRoundRect(bounds, new float[] {radius, radius, radius, radius, 0, 0, 0, 0}, Path.Direction.CW);
        } else {
            shape.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        }
        fill.setColor(color);
        canvas.drawPath(shape, fill);
        if (stroke != 0) {
            fill.setColor(stroke);
            fill.setStrokeWidth(density);
            fill.setStyle(Paint.Style.STROKE);
            canvas.drawPath(shape, fill);
            fill.setStyle(Paint.Style.FILL);
        }
    }

    private void whiteLayer(XC_MethodHook.MethodHookParam param, View view, int color) {
        if (view.getWidth() > 0 && view.getHeight() > 0) {
            iconLayer.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            Canvas canvas = (Canvas) param.args[0];
            int x = view.getScrollX();
            int y = view.getScrollY();
            param.setObjectExtra("overlayLayer",
                    canvas.saveLayer(x, y, x + view.getWidth(), y + view.getHeight(), iconLayer));
        }
    }

    private static void restoreLayer(XC_MethodHook.MethodHookParam param) {
        if (param.getObjectExtra("overlayLayer") instanceof Integer saved) {
            ((Canvas) param.args[0]).restoreToCount(saved);
        }
    }

    private static void tintForDraw(XC_MethodHook.MethodHookParam param, Drawable drawable, int target) {
        if (drawable != null && isMonochromeDarkDrawable(drawable.getCurrent())) {
            tintForDraw(param, drawable, target, "overlayIcons");
        }
    }

    static void tintCloudIcon(XC_MethodHook.MethodHookParam param, Drawable drawable, int target) {
        if (drawable != null) {
            tintForDraw(param, drawable, target, "cloudIcons");
        }
    }

    private static void tintForDraw(XC_MethodHook.MethodHookParam param, Drawable drawable, int target, String key) {
        @SuppressWarnings("unchecked")
        ArrayList<IconEdit> edits = (ArrayList<IconEdit>) param.getObjectExtra(key);
        if (edits == null) {
            edits = new ArrayList<>();
            param.setObjectExtra(key, edits);
        }
        edits.add(new IconEdit(drawable, drawable.getCallback(), drawable.getColorFilter()));
        drawable.setCallback(null);
        drawable.setColorFilter(new PorterDuffColorFilter(target, PorterDuff.Mode.SRC_IN));
    }

    private static void restoreIcons(XC_MethodHook.MethodHookParam param) {
        restoreIcons(param, "overlayIcons");
    }

    static void restoreCloudIcons(XC_MethodHook.MethodHookParam param) {
        restoreIcons(param, "cloudIcons");
    }

    private static void restoreIcons(XC_MethodHook.MethodHookParam param, String key) {
        if (param.getObjectExtra(key) instanceof ArrayList<?> edits) {
            for (int i = edits.size() - 1; i >= 0; i--) {
                IconEdit edit = (IconEdit) edits.get(i);
                try {
                    edit.drawable().setColorFilter(edit.original());
                } finally {
                    edit.drawable().setCallback(edit.callback());
                }
            }
        }
    }

    private static void disablePanelBlur(View view, View panel, ArrayList<BlurOverride> changes) {
        disableBlur(view, changes);
        if (view instanceof ViewGroup group && !(view instanceof ListView)) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if ((view != panel && isAncestor(child, panel)) || view == panel || PANELS.contains(entry(child))
                        || namedType(child.getClass(), "PopupBackground", "PopupDecor", "Blur")) {
                    disablePanelBlur(child, panel, changes);
                }
            }
        }
    }

    private static void disableBlur(Object target, ArrayList<BlurOverride> changes) {
        overrideBlur(target, "setUseBackgroundBlur", "isUseBackgroundBlur", "mUseBackgroundBlur",
                boolean.class, false, changes);
        overrideBlur(target, "setBlurEffectEnable", "isBlurEffectEnabled", "mBlurEffectEnable",
                boolean.class, false, changes);
        overrideBlur(target, "setEnableBlur", "isEnableBlur", "mEnableBlur", boolean.class, false, changes);
        overrideBlur(target, "setBackgroundBlurRadius", "getBackgroundBlurRadius", "mBackgroundBlurRadius",
                int.class, 0, changes);
    }

    private static void overrideBlur(Object target, String setter, String getter, String fieldName,
            Class<?> parameter, Object disabled, ArrayList<BlurOverride> changes) {
        Method write = optionalMethod(target.getClass(), setter, parameter);
        if (write == null) {
            return;
        }
        try {
            Method read = optionalMethod(target.getClass(), getter);
            Object original = read != null ? read.invoke(target) : null;
            if (original == null) {
                Object host = target instanceof Window window ? window.peekDecorView() : target;
                if (host != null) {
                    for (Class<?> type = host.getClass(); type != null; type = type.getSuperclass()) {
                        try {
                            original = GlassModule.field(type, fieldName).get(host);
                            break;
                        } catch (NoSuchFieldException ignored) {
                        }
                    }
                }
            }
            if (!disabled.equals(original)) {
                write.invoke(target, disabled);
                if (original != null) {
                    changes.add(new BlurOverride(target, write, original));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
        }
    }

    private static void restoreBlur(ArrayList<BlurOverride> changes) {
        for (int i = changes.size() - 1; i >= 0; i--) {
            BlurOverride edit = changes.get(i);
            try {
                edit.setter().invoke(edit.target(), edit.original());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
        }
        changes.clear();
    }

    private static boolean disabled(View view) {
        for (View node = view; node != null; node = parent(node)) {
            if (!node.isEnabled()) {
                return true;
            }
        }
        return false;
    }

    private static void invalidateSubtree(View view) {
        view.invalidate();
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                invalidateSubtree(group.getChildAt(i));
            }
        }
    }

    private static boolean isArtwork(View view) {
        for (View node = view; node != null; node = parent(node)) {
            String name = entry(node);
            if (name.contains("poster") || name.contains("promo") || name.contains("banner")
                    || name.contains("badge") || name.contains("red_dot")) {
                return true;
            }
        }
        return false;
    }

    private static boolean excludedWindow(Class<?> type) {
        return namedType(type, "Permission", "GrantPermissions", "RequestRole", "RoleRequest", "ColorPicker");
    }

    private static boolean protectedContent(View view) {
        String name = entry(view).replace("_", "");
        if (view instanceof WebView || view instanceof SurfaceView || view instanceof TextureView
                || namedType(view.getClass(), "ColorPicker", "ColorWheel", "SpectrumPicker", "CameraView", "VideoView")
                || name.contains("colorpicker") || name.contains("colorwheel")) {
            return true;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (protectedContent(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static View first(View root, String[] names) {
        for (String name : names) {
            View result = find(root, name);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private static View find(View view, String name) {
        if (name.equals(entry(view))) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View resolvePopupPanel(View content) {
        View wrapper = first(content, new String[] {"coui_popup_wrapper", "popup_wrapper"});
        if (wrapper != null) {
            return wrapper;
        }
        if (namedType(content.getClass(), "PopupMenuRoot", "PopupRoot") && content instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE) {
                    return child;
                }
            }
        }
        return content;
    }

    private static View findList(View view, int remaining) {
        if (view instanceof ListView || namedType(view.getClass(), "RecyclerView")) {
            return view;
        }
        if (remaining > 0 && view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findList(group.getChildAt(i), remaining - 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean containsType(View view, String name) {
        if (isType(view, name)) {
            return true;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsType(group.getChildAt(i), name)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isType(View view, String name) {
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            if (name.equals(type.getName())) {
                return true;
            }
        }
        return false;
    }

    static boolean namedType(Class<?> type, String... parts) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (String part : parts) {
                if (current.getSimpleName().contains(part)) {
                    return true;
                }
            }
        }
        return false;
    }

    static Activity activity(Context context) {
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) {
                return activity;
            }
            Context base = wrapper.getBaseContext();
            if (base == context) {
                break;
            }
            context = base;
        }
        return null;
    }

    private static View parent(View view) {
        return view.getParent() instanceof View parent ? parent : null;
    }

    private static boolean isAncestor(View ancestor, View descendant) {
        for (View node = descendant; node != null; node = parent(node)) {
            if (node == ancestor) {
                return true;
            }
        }
        return false;
    }

    static String entry(View view) {
        int id = view.getId();
        if (id != View.NO_ID && id != 0) {
            try {
                return view.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
            } catch (Resources.NotFoundException ignored) {
            }
        }
        return "";
    }

    static float density(View view) {
        return view.getResources().getDisplayMetrics().density;
    }

    private static float pillRadius(View view) {
        return view.getHeight() / (2f * density(view));
    }

    private static Object invoke(Object target, String name) {
        Method method = optionalMethod(target.getClass(), name);
        if (method != null) {
            try {
                return method.invoke(target);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            }
        }
        return null;
    }

    private static Method optionalMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return GlassModule.exact(current, name, params);
            } catch (NoSuchMethodException ignored) {
            } catch (RuntimeException | LinkageError ignored) {
                return null;
            }
        }
        return null;
    }

    private static Field optionalField(Class<?> type, String name) {
        try {
            return GlassModule.field(type, name);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            XposedBridge.log(unavailable);
            return null;
        }
    }

    private static Field quietField(Class<?> type, String name) {
        try {
            return GlassModule.field(type, name);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    private static void installOnDraw(ClassLoader loader, String name, XC_MethodHook callback) {
        try {
            Class<?> type = GlassModule.load(loader, name);
            Method method = optionalMethod(type, "onDraw", Canvas.class);
            if (method == null || method.getDeclaringClass() == View.class) {
                return;
            }
            GlassModule.addHook(new ArrayList<>(), method, callback);
            GlassModule.deoptimizeIfAvailable(method);
        } catch (ClassNotFoundException ignored) {
        } catch (RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void hook(Class<?> type, String name, XC_MethodHook callback, Class<?>... params) {
        try {
            Method method = GlassModule.exact(type, name, params);
            GlassModule.addHook(new ArrayList<>(), method, callback);
            GlassModule.deoptimizeIfAvailable(method);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static void deoptimize(Class<?> type, String name, Class<?>... params) {
        try {
            GlassModule.deoptimizeIfAvailable(GlassModule.exact(type, name, params));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static final class Overlay {
        private final WeakReference<View> owner;
        private final WeakReference<View> panel;
        private final WeakReference<View> list;
        private final boolean popup;
        private final boolean sheet;
        private final Predicate<View> pageActive;
        private boolean blocked;
        private boolean blurActive;

        private Overlay(View owner, View panel, boolean popup, boolean sheet, Predicate<View> pageActive) {
            this.owner = new WeakReference<>(owner);
            this.panel = new WeakReference<>(panel);
            this.list = new WeakReference<>(popup ? findList(panel, 5) : null);
            this.popup = popup;
            this.sheet = sheet;
            this.pageActive = pageActive;
        }
    }

    private record BlurOverride(Object target, Method setter, Object original) {
    }

    private record IconEdit(Drawable drawable, Drawable.Callback callback, ColorFilter original) {
    }
}
