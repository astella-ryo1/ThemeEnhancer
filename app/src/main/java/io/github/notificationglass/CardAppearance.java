package io.github.notificationglass;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.util.TypedValue;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.ImageView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;

final class CardAppearance {
    private static final RectF SURFACE_RECT = new RectF();
    private static final Path SURFACE_PATH = new Path();
    private static final float[] SURFACE_CORNERS = new float[4];
    private static final Set<String> MESSAGE_CARDS = Set.of("mms_bg_main_page_card", "mms_bg_push_message_normal",
            "mms_bg_common_card", "mms_bg_common_card_normal", "smart_bg_common_card",
            "mms_bg_quick_card", "mms_bg_quick_card_normal", "mms_bg_card_receive_normal");
    private static final Set<String> MESSAGE_CARD_FOOTER = Set.of("conv_list_card_gradient",
            "card_expand_bg_bottom_corner");
    private static final Set<String> SETTINGS_CARDS = Set.of("coui_preference_card_background",
            "coui_preference_card_bg", "coui_preference_background", "coui_card_background",
            "coui_preference_item_background");

    static void installMessages(ClassLoader loader, Supplier<LockWallpaper> wallpaper)
            throws ReflectiveOperationException {
        Class<?> foreground = GlassModule.load(loader, "com.opos.mms.common.widget.ForegroundLinearLayout");
        Field bgField = field(foreground, "c");
        var draw = GlassModule.exact(foreground, "draw", Canvas.class);
        GlassModule.addHook(new ArrayList<>(), draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                Drawable bg = (Drawable) bgField.get(view);
                if (bg == null) {
                    return;
                }
                if (bg.getCallback() == null) {
                    bg.setCallback(view);
                }
                LockWallpaper follow = wallpaper.get();
                if (follow == null) {
                    return;
                }
                if (bg instanceof CardDrawable) {
                    follow.observeView(view);
                } else if (follow.cardMode() != SurfaceOptions.DEFAULT) {
                    CardDrawable wrapped = new CardDrawable(bg, follow, false);
                    wrapped.setCallback(view);
                    bgField.set(view, follow.track(wrapped));
                    follow.observeView(view);
                }
            }
        });
    }

    static Drawable resource(String pkg, Resources resources, int id, Drawable original, LockWallpaper follow) {
        try {
            if (pkg.equals(resources.getResourcePackageName(id))) {
                String name = resources.getResourceEntryName(id);
                if ("com.android.settings".equals(pkg) || "com.android.phone".equals(pkg)) {
                    Drawable segmented = appListResource(name, original,
                            view -> !"com.android.settings".equals(pkg) || SettingsPageBackgrounds.isTrackedWindow(view)
                                    ? follow : null);
                    if (segmented != original) {
                        return follow.track(segmented);
                    }
                }
                boolean messages = "com.android.mms".equals(pkg);
                if (messages && MESSAGE_CARD_FOOTER.contains(name) && !(original instanceof CardFooter)) {
                    return follow.track(new CardFooter(original, follow, "conv_list_card_gradient".equals(name)));
                }
                boolean card = messages && MESSAGE_CARDS.contains(name)
                        || ("com.android.settings".equals(pkg) || "com.android.phone".equals(pkg))
                                && SETTINGS_CARDS.contains(name);
                if (card && !(original instanceof CardDrawable)) {
                    return follow.track(new CardDrawable(original, follow, "com.android.phone".equals(pkg)));
                }
            }
        } catch (Resources.NotFoundException unavailable) {
            // Keep the drawable for resource IDs outside the app.
        }
        return original;
    }

    private enum AppListPiece {
        HEAD(true, false), BODY(false, false), FOOT(false, true), FULL(true, true), DIVIDER(false, false);

        final boolean topRounded;
        final boolean bottomRounded;

        AppListPiece(boolean topRounded, boolean bottomRounded) {
            this.topRounded = topRounded;
            this.bottomRounded = bottomRounded;
        }
    }

    private static Drawable appListResource(String name, Drawable original, Function<View, LockWallpaper> wallpaper) {
        AppListPiece piece = switch (name) {
            case "card_list_item_head_bg" -> AppListPiece.HEAD;
            case "card_list_item_body_bg" -> AppListPiece.BODY;
            case "card_list_item_foot_bg" -> AppListPiece.FOOT;
            case "card_list_item_full_bg", "search_card_list_item_full_bg" ->
                    AppListPiece.FULL;
            case "list_item_divider" -> AppListPiece.DIVIDER;
            default -> null;
        };
        return piece == null || original instanceof AppListDrawable ? original
                : new AppListDrawable(original, wallpaper, piece);
    }

    static void installAppListResources(String pkg, Function<View, LockWallpaper> wallpaper)
            throws ReflectiveOperationException {
        Class<?> impl = GlassModule.load(Resources.class.getClassLoader(), "android.content.res.ResourcesImpl");
        Method load = GlassModule.exact(impl, "loadDrawable", Resources.class, android.util.TypedValue.class,
                int.class, int.class, Resources.Theme.class, boolean.class);
        GlassModule.addHook(new ArrayList<>(), load, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !(param.getResult() instanceof Drawable original)) {
                    return;
                }
                Resources resources = (Resources) param.args[0];
                int id = (int) param.args[2];
                try {
                    if (pkg.equals(resources.getResourcePackageName(id))) {
                        Drawable styled = appListResource(resources.getResourceEntryName(id), original, wallpaper);
                        if (styled != original) {
                            param.setResult(styled);
                        }
                    }
                } catch (Resources.NotFoundException unavailable) {
                    // Keep drawables outside the scoped package.
                }
            }
        });
    }

    static void installAppListDividers(ClassLoader loader, Function<View, LockWallpaper> wallpaper)
            throws ReflectiveOperationException {
        Class<?> recycler = GlassModule.load(loader, "androidx.recyclerview.widget.RecyclerView");
        Class<?> state = GlassModule.load(loader, recycler.getName() + "$State");
        Class<?> decoration = GlassModule.load(loader, "androidx.recyclerview.widget.DividerItemDecoration");
        Method getDrawable = GlassModule.exact(decoration, "getDrawable");
        Method draw = GlassModule.exact(decoration, "onDraw", Canvas.class, recycler, state);
        GlassModule.addHook(new ArrayList<>(), draw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws ReflectiveOperationException {
                View list = (View) param.args[1];
                LockWallpaper follow = wallpaper.apply(list);
                if (follow != null && getDrawable.invoke(param.thisObject) instanceof AppListDrawable divider
                        && divider.piece == AppListPiece.DIVIDER) {
                    param.setObjectExtra("appListDivider", divider);
                    param.setObjectExtra("appListDividerOwner", divider.decorationOwner);
                    divider.decorationOwner = list;
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("appListDivider") instanceof AppListDrawable divider) {
                    divider.decorationOwner = (View) param.getObjectExtra("appListDividerOwner");
                }
            }
        });
        GlassModule.deoptimizeIfAvailable(draw);
    }

    private static boolean appListCardsActive(View view, LockWallpaper follow) {
        return follow != null && follow.modificationsEnabled() && follow.cardMode() != SurfaceOptions.DEFAULT
                && isApplicationCardHost(view);
    }

    static boolean hasAppListBackground(View view) {
        return view.getBackground() instanceof AppListDrawable;
    }

    static boolean drawAppListRow(View view, Canvas canvas, LockWallpaper follow) {
        return CardListRenderer.drawAppListRow(view, canvas, follow);
    }

    static void installContactDetails(ClassLoader loader, Supplier<LockWallpaper> wallpaper)
            throws ReflectiveOperationException {
        Class<?> card = GlassModule.load(loader, "com.coui.appcompat.cardlist.COUICardListSelectedItemLayout");
        Class<?> nativeBackground = GlassModule.load(loader, card.getName() + "$1");
        Field owner = field(nativeBackground, "this$0");
        Field path = field(card, "mPath");
        Field top = field(card, "mTopRounded");
        Field bottom = field(card, "mBottomRounded");
        Field cardRect = field(card, "mCardRect");
        Field radius = field(card, "mRadius");
        Field horizontalMargin = field(card, "mHorizontalMargin");
        Field drawPathType = field(card, "mIsDrawPathType");
        var draw = GlassModule.exact(nativeBackground, "draw", Canvas.class);
        WeakHashMap<View, Boolean> boundRows = new WeakHashMap<>();
        try {
            Class<?> adapter = GlassModule.load(loader, "com.android.contacts.detail.ViewAdapter");
            Method bind = GlassModule.exact(adapter, "t0", View.class, int.class);
            GlassModule.addHook(new ArrayList<>(), bind, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!param.hasThrowable() && card.isInstance(param.args[0])) {
                        View row = (View) param.args[0];
                        synchronized (boundRows) {
                            boundRows.put(row, Boolean.TRUE);
                        }
                        LockWallpaper follow = wallpaper.get();
                        if (follow != null) {
                            follow.observeView(row);
                        }
                    }
                }
            });
            GlassModule.deoptimizeIfAvailable(bind);
        } catch (ReflectiveOperationException ignored) {
            // Keep the draw hook active via host-page matching if ViewAdapter changes.
        }
        GlassModule.addHook(new ArrayList<>(), draw, new XC_MethodHook() {
            private final Rect bounds = new Rect();
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF fallbackRect = new RectF();
            private final float[] fallbackRadii = new float[8];
            private final Path fallbackPath = new Path();

            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                LockWallpaper follow = wallpaper.get();
                if (!DarkOverlayAppearance.ready(follow, false)) return;
                View view = (View) owner.get(param.thisObject);
                if (view == null || view.getWidth() == 0 || view.getHeight() == 0) {
                    return;
                }
                synchronized (boundRows) {
                    if (!boundRows.containsKey(view) && !isContactCardHost(view)) {
                        return;
                    }
                }
                follow.observeView(view);
                RectF cardArea = (RectF) cardRect.get(view);
                if (cardArea != null && !cardArea.isEmpty()) {
                    cardArea.round(bounds);
                } else {
                    int margin = Math.max(0, horizontalMargin.getInt(view));
                    int left = Math.min(margin, view.getWidth() / 2);
                    int right = Math.max(left, view.getWidth() - margin);
                    bounds.set(left, 0, right, view.getHeight());
                }
                if (bounds.isEmpty()) {
                    return;
                }
                boolean topRounded = top.getBoolean(view);
                boolean bottomRounded = bottom.getBoolean(view);
                Path shape = (Path) path.get(view);
                if (!drawPathType.getBoolean(view) || shape == null || shape.isEmpty()) {
                    float corner = radius.getFloat(view);
                    float topRadius = topRounded ? corner : 0f;
                    float bottomRadius = bottomRounded ? corner : 0f;
                    fallbackRadii[0] = topRadius;
                    fallbackRadii[1] = topRadius;
                    fallbackRadii[2] = topRadius;
                    fallbackRadii[3] = topRadius;
                    fallbackRadii[4] = bottomRadius;
                    fallbackRadii[5] = bottomRadius;
                    fallbackRadii[6] = bottomRadius;
                    fallbackRadii[7] = bottomRadius;
                    fallbackRect.set(bounds);
                    fallbackPath.reset();
                    fallbackPath.addRoundRect(fallbackRect, fallbackRadii, Path.Direction.CW);
                    shape = fallbackPath;
                }
                Canvas canvas = (Canvas) param.args[0];
                int save = canvas.save();
                try {
                    canvas.clipPath(shape);
                    fill.setColor(view.isPressed() ? 0x33FFFFFF : 0x1FFFFFFF);
                    canvas.drawRect(bounds, fill);
                    if (SurfaceOptions.isGlass(follow.cardMode())) {
                        LiquidGlass.drawGlassGrain(canvas, bounds, null, 255);
                    }
                } finally {
                    canvas.restoreToCount(save);
                }
                param.setResult(null);
            }
        });
    }

    private static boolean isContactCardHost(View view) {
        if (!isApplicationCardHost(view)) {
            return false;
        }
        if (view.getId() == 0x7f0b011d) {
            return true;
        }
        String activity = activityName(view.getContext());
        return activity != null && (activity.contains("Detail") || activity.contains("CallHistory")
                || activity.contains("QuickContact") || activity.contains("Settings")
                || activity.contains("Preference"));
    }

    private static boolean isApplicationCardHost(View view) {
        View root = view.getRootView();
        return root != null && root.getLayoutParams() instanceof WindowManager.LayoutParams lp
                && lp.type == WindowManager.LayoutParams.TYPE_BASE_APPLICATION;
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

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static void installSettings(ClassLoader loader, Supplier<LockWallpaper> wallpaper)
            throws ReflectiveOperationException {
        installSettings(loader, wallpaper, null);
    }

    static void installSettings(ClassLoader loader, Supplier<LockWallpaper> wallpaper, Predicate<View> scopedHost)
            throws ReflectiveOperationException {
        installSettings(loader, wallpaper, scopedHost, false);
    }

    static void installSettings(ClassLoader loader, Supplier<LockWallpaper> wallpaper,
            Predicate<View> scopedHost, boolean securityPermission) throws ReflectiveOperationException {
        Class<?> preference = GlassModule.load(loader, "androidx.preference.Preference");
        java.lang.reflect.Method bind = null;
        try {
            Class<?> holder = GlassModule.load(loader, "androidx.preference.PreferenceViewHolder");
            bind = GlassModule.exact(preference, "onBindViewHolder", holder);
        } catch (ClassNotFoundException | NoSuchMethodException obfuscated) {
            for (java.lang.reflect.Method candidate : preference.getDeclaredMethods()) {
                if ("onBindViewHolder".equals(candidate.getName()) && candidate.getParameterCount() == 1) {
                    candidate.setAccessible(true);
                    bind = candidate;
                    break;
                }
            }
        }
        if (bind == null && securityPermission) {
            Class<?> holder = GlassModule.load(loader, "androidx.preference.l");
            bind = GlassModule.exact(preference, "c0", holder);
        }
        if (bind == null) {
            throw new NoSuchMethodException("androidx.preference.Preference.onBindViewHolder");
        }
        Field item = bind.getParameterTypes()[0].getField("itemView");
        GlassModule.addHook(new ArrayList<>(), bind,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        LockWallpaper follow = wallpaper.get();
                        if (follow == null || param.hasThrowable() || !(item.get(param.args[0]) instanceof View view)) {
                            return;
                        }
                        // Subclasses finish configuring the card after the base binder returns.
                        view.post(() -> {
                            if (scopedHost == null || isApplicationCardHost(view)
                                    && scopedHost.test(view) && !isCardListView(view)) {
                                wrapPreference(view, follow);
                            }
                        });
                    }
                });
    }

    private static void wrapPreference(View view, LockWallpaper follow) {
        Drawable original = view.getBackground();
        if (original == null || original instanceof CardDrawable || original instanceof AppListDrawable
                || SettingsPageBackgrounds.isAppListPage(view) || isPreferenceCategoryHeader(view)
                || !view.isAttachedToWindow()) {
            return;
        }
        Outline outline = new Outline();
        original.getOutline(outline);
        String type = original.getClass().getName();
        if (outline.getRadius() <= 0f && !type.startsWith("com.coui.appcompat.cardlist.")
                && !type.contains("COUIRound") && !type.contains("COUISpotLight")) {
            return;
        }
        int left = view.getPaddingStart();
        int right = view.getPaddingEnd();
        int top = view.getPaddingTop();
        int bottom = view.getPaddingBottom();
        view.setBackground(follow.track(new CardDrawable(original, follow, true)));
        view.setPaddingRelative(left, top, right, bottom);
    }

    private static boolean isPreferenceCategoryHeader(View view) {
        if (view.isClickable() || isCardListView(view)) {
            return false;
        }
        for (Class<?> type = view.getClass(); type != null && type != View.class; type = type.getSuperclass()) {
            if ("COUICustomLinearLayoutForPreference".equals(type.getSimpleName())) {
                return true;
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i).getVisibility() == View.VISIBLE) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    static boolean isCardListView(View view) {
        for (Class<?> type = view.getClass(); type != null; type = type.getSuperclass()) {
            String name = type.getName();
            if ("com.coui.appcompat.cardlist.COUICardListSelectedItemLayout".equals(name)
                    || "com.coui.appcompat.preference.COUICustomListSelectedLinearLayout".equals(name)
                    || "com.oplus.powermanager.fuelgaue.basic.customized.CardListSelectedItemLayout".equals(name)
                    || "com.oplus.linker.entrance.ui.view.CornerListSelectedItemLayout".equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasStandaloneArtwork(View view) {
        for (View node = view; node != null; node = node.getParent() instanceof View parent ? parent : null) {
            if (isCardListView(node)) {
                return false;
            }
        }
        return hasCardImage(view, 3);
    }

    private static boolean hasCardImage(View view, int depth) {
        if (view instanceof ImageView image && !(view instanceof android.widget.ImageButton)
                && image.getDrawable() != null && image.getVisibility() == View.VISIBLE) {
            float dp = 20f * view.getResources().getDisplayMetrics().density;
            return image.getWidth() >= dp && image.getHeight() >= dp
                    && !(view.getParent() instanceof View parent && parent.getId() == android.R.id.widget_frame);
        }
        if (depth > 0 && view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasCardImage(group.getChildAt(i), depth - 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean drawCardListBackground(View view, Canvas canvas, LockWallpaper follow) {
        return CardListRenderer.draw(view, canvas, follow, false);
    }

    static boolean drawSecurityCardListBackground(View view, Canvas canvas, LockWallpaper follow) {
        return CardListRenderer.draw(view, canvas, follow, true);
    }

    static boolean drawLiquidGlassRoundedCard(View view, Canvas canvas, LockWallpaper follow, float radiusDp) {
        return CardListRenderer.drawRoundedCard(view, canvas, follow, radiusDp);
    }

    static boolean drawForcedLiquidGlassRoundedCard(View view, Canvas canvas, LockWallpaper follow, float radiusDp) {
        if (!CardListRenderer.canDrawCard(view, follow) || !(radiusDp > 0f)) {
            return false;
        }
        float radiusPx = radiusDp * view.getResources().getDisplayMetrics().density;
        if (isCardListView(view)) {
            return CardListRenderer.drawStandaloneCardListSurface(view, canvas, follow, radiusPx);
        }
        CardListRenderer.drawSurface(view, canvas, follow,
                CardListRenderer.roundedCardPathPx(view, radiusPx), radiusPx);
        return true;
    }

    static void syncNativeBackgroundBounds(View view) {
        Drawable background = view.getBackground();
        if (background == null) {
            return;
        }
        Rect bounds = background.getBounds();
        if (bounds.left != 0 || bounds.top != 0 || bounds.right != view.getWidth()
                || bounds.bottom != view.getHeight()) {
            background.setBounds(0, 0, view.getWidth(), view.getHeight());
            view.invalidateOutline();
        }
    }

    static boolean drawSettingsSearchSurface(View view, Canvas canvas, LockWallpaper follow, String entry) {
        if (view.getWidth() <= 0 || view.getHeight() <= 0 || !DarkOverlayAppearance.ready(follow, false)) {
            return false;
        }
        if ("ai_search_container".equals(entry) && view.getBackground() != null) {
            CardListRenderer.drawSearchCard(view, canvas, follow, true, true);
            return true;
        }
        if ("icon_title".equals(entry) && view.getBackground() != null && hasChildEntry(view, "head_title")) {
            CardListRenderer.drawSearchCard(view, canvas, follow, true, false);
            return true;
        }
        if (CardListRenderer.isViewType(view, "com.coui.appcompat.chip.COUIChip")) {
            if (follow.cardMode() == SurfaceOptions.GLASS) {
                boolean active = view.isPressed()
                        || (view instanceof android.widget.CompoundButton chip && chip.isChecked());
                CardListRenderer.drawChipLiquid(view, canvas, follow, active);
                return true;
            }
            float density = view.getResources().getDisplayMetrics().density;
            float radiusDp = density > 0f ? view.getHeight() / (2f * density) : 18f;
            int fill = (view instanceof android.widget.CompoundButton chip && chip.isChecked())
                    ? 0x38FFFFFF : 0x24FFFFFF;
            if (follow.cardMode() == SurfaceOptions.FLAT_GLASS) {
                boolean active = view.isPressed()
                        || (view instanceof android.widget.CompoundButton chip && chip.isChecked());
                Rect chipBounds = new Rect(0, 0, view.getWidth(), view.getHeight());
                Path chipPath = new Path();
                float r = view.getHeight() * 0.5f;
                chipPath.addRoundRect(0f, 0f, view.getWidth(), view.getHeight(), r, r, Path.Direction.CW);
                float[] chipCorners = new float[]{r, r, r, r};
                follow.observeView(view);
                if (follow.pageWallpaperReady()) {
                    boolean dim = follow.isWindowDimmed(view);
                    LiquidGlass.drawFlatGlassBackdrop(canvas, view, chipBounds, chipCorners, chipPath,
                            follow.shadeGlassOpacity(255),
                            (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
                }
                LiquidGlass.drawFlatGlassOverlay(canvas, view, chipBounds, chipCorners, chipPath, 255, active);
                return true;
            }
            return drawRoundedCardBackground(view, canvas, follow, radiusDp, radiusDp, fill, 0x40FFFFFF);
        }
        return false;
    }

    private static boolean hasChildEntry(View view, String target) {
        if (!(view instanceof ViewGroup group)) {
            return false;
        }
        Resources resources = view.getResources();
        for (int i = 0; i < group.getChildCount(); i++) {
            int id = group.getChildAt(i).getId();
            if (id != View.NO_ID) {
                try {
                    if (target.equals(resources.getResourceEntryName(id))) {
                        return true;
                    }
                } catch (Resources.NotFoundException ignored) {
                }
            }
        }
        return false;
    }

    private static boolean isEntry(View view, String target) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return false;
        }
        try {
            return target.equals(view.getResources().getResourceEntryName(id));
        } catch (Resources.NotFoundException ignored) {
            return false;
        }
    }

    private static boolean isSettingsIconCard(View view) {
        return "com.oplus.settings.widget.LinearLayoutWithCard".equals(view.getClass().getName())
                && !hasAppListBackground(view);
    }

    static boolean isSettingsGuessCard(View view) {
        return isSettingsIconCard(view) && isEntry(view, "search_guess_card_root");
    }

    static boolean canDrawSettingsIconCard(View view, LockWallpaper follow) {
        return view.getWidth() > 0 && view.getHeight() > 0
                && follow.modificationsEnabled() && follow.cardMode() != SurfaceOptions.DEFAULT;
    }

    static boolean drawSettingsIconCard(View view, Canvas canvas, LockWallpaper follow) {
        boolean guessCard = isSettingsGuessCard(view);
        if (!guessCard && (!isSettingsIconCard(view) || !hasStandaloneArtwork(view))) {
            return false;
        }
        follow.observeView(view);
        if (!canDrawSettingsIconCard(view, follow)) {
            return false;
        }
        syncNativeBackgroundBounds(view);
        CardListRenderer.drawIconCardSurface(view, canvas, follow);
        return true;
    }

    static boolean drawSettingsMessageCard(View view, Canvas canvas, LockWallpaper follow, String entry) {
        if (entry == null || !entry.startsWith("message_entry_")
                || !"androidx.constraintlayout.widget.ConstraintLayout".equals(view.getClass().getName())
                || hasAppListBackground(view) || view.getBackground() == null) {
            return false;
        }
        follow.observeView(view);
        if (!canDrawSettingsIconCard(view, follow)) {
            return false;
        }
        syncNativeBackgroundBounds(view);
        CardListRenderer.drawMessageCardSurface(view, canvas, follow);
        return true;
    }

    static boolean drawRoundedCardBackground(View view, Canvas canvas, LockWallpaper follow,
            float topDp, float bottomDp) {
        return CardListRenderer.drawFlatOption(view, canvas, follow, topDp, bottomDp);
    }

    static boolean drawRoundedCardBackground(View view, Canvas canvas, LockWallpaper follow,
            float topDp, float bottomDp, int glassFill, int glassPressedFill) {
        return CardListRenderer.drawRounded(view, canvas, follow, topDp, bottomDp,
                glassFill, glassPressedFill);
    }

    static boolean drawRoundedCardBackground(View view, Canvas canvas, LockWallpaper follow,
            float radiusDp, int glassFill, int glassPressedFill) {
        return drawFrostedCardBackground(view, canvas, follow, radiusDp, radiusDp, glassFill, glassPressedFill);
    }

    static boolean drawFrostedCardBackground(View view, Canvas canvas, LockWallpaper follow,
            float topDp, float bottomDp, int glassFill, int glassPressedFill) {
        return CardListRenderer.drawRounded(view, canvas, follow, topDp, bottomDp,
                glassFill, glassPressedFill, true);
    }

    static void drawFrostedCard(View view, Canvas canvas, LockWallpaper follow,
            Rect bounds, Path shape, int fillColor, int backdropOpacity) {
        CardListRenderer.drawFrostedCard(view, canvas, follow, bounds, shape, fillColor, backdropOpacity);
    }

    private static void drawCardSurface(Canvas canvas, View view, Rect bounds, Path clipShape,
            LockWallpaper follow, LockScreenGlass.Surface glass, Paint fill,
            float topEdge, float bottomEdge, float cornerRadius) {
        if (follow.cardMode() == SurfaceOptions.FLAT_GLASS) {
            float r = cornerRadius > 0f ? cornerRadius : 18f * view.getResources().getDisplayMetrics().density;
            Path effectivePath = clipShape;
            if (effectivePath == null) {
                SURFACE_RECT.set(bounds);
                SURFACE_PATH.rewind();
                SURFACE_PATH.addRoundRect(SURFACE_RECT, r, r, Path.Direction.CW);
                effectivePath = SURFACE_PATH;
            }
            float[] flatCorners = new float[]{r, r, r, r};
            follow.observeView(view);
            if (follow.pageWallpaperReady()) {
                boolean dim = follow.isWindowDimmed(view);
                LiquidGlass.drawFlatGlassBackdrop(canvas, view, bounds, flatCorners, effectivePath,
                        follow.shadeGlassOpacity(255),
                        (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
            }
            LiquidGlass.drawFlatGlassOverlay(canvas, view, bounds, flatCorners, effectivePath, 255, view.isPressed());
        } else if (follow.cardMode() == SurfaceOptions.GLASS) {
            if (topEdge == 0f && bottomEdge == 0f) {
                float r = cornerRadius > 0f ? cornerRadius : 18f * view.getResources().getDisplayMetrics().density;
                Path effectivePath = clipShape;
                if (effectivePath == null) {
                    SURFACE_RECT.set(bounds);
                    SURFACE_PATH.rewind();
                    SURFACE_PATH.addRoundRect(SURFACE_RECT, r, r, Path.Direction.CW);
                    effectivePath = SURFACE_PATH;
                }
                CardListRenderer.drawLiquidCard(view, canvas, follow, bounds, effectivePath, r,
                        true, true, view.isPressed());
            } else {
                follow.drawCardBackdrop(canvas, bounds, view);
                glass.setBounds(bounds);
                if (clipShape != null) {
                    glass.draw(canvas, clipShape, topEdge, bottomEdge);
                } else {
                    glass.setCornerRadius(cornerRadius);
                    glass.draw(canvas);
                }
            }
        } else {
            boolean night = ThemeBackgrounds.systemNight(view.getResources());
            SurfacePalette palette = follow.surfacePalette(night);
            int base = view.isPressed() ? palette.cardPressed() : palette.cardFill();
            fill.setColor(base);
            if (clipShape != null) {
                canvas.drawPath(clipShape, fill);
            } else {
                canvas.drawRect(bounds, fill);
            }
            int borderColor = palette.cardBorder();
            if (Color.alpha(borderColor) > 0 && clipShape != null) {
                Paint.Style priorStyle = fill.getStyle();
                float priorStroke = fill.getStrokeWidth();
                int save = canvas.save();
                try {
                    canvas.clipPath(clipShape);
                    fill.setStyle(Paint.Style.STROKE);
                    fill.setStrokeWidth(view.getResources().getDisplayMetrics().density * 1.2f);
                    fill.setColor(borderColor);
                    canvas.drawPath(clipShape, fill);
                } finally {
                    fill.setStyle(priorStyle);
                    fill.setStrokeWidth(priorStroke);
                    canvas.restoreToCount(save);
                }
            }
        }
    }

    private static void trackWindowScroll(View view, WeakHashMap<View, int[]> trackedPositions,
            LockWallpaper wallpaper) {
        int[] pos = trackedPositions.get(view);
        if (pos != null) {
            view.getLocationInWindow(pos);
            return;
        }
        int[] initial = new int[2];
        view.getLocationInWindow(initial);
        trackedPositions.put(view, initial);
        ViewTreeObserver.OnPreDrawListener preDraw = new ViewTreeObserver.OnPreDrawListener() {
            private final int[] current = new int[2];

            @Override
            public boolean onPreDraw() {
                if (view.isAttachedToWindow() && view.isShown()
                        && SurfaceOptions.isGlass(wallpaper.cardMode())) {
                    view.getLocationInWindow(current);
                    if (current[0] != initial[0] || current[1] != initial[1]) {
                        initial[0] = current[0];
                        initial[1] = current[1];
                        view.invalidate();
                    }
                }
                return true;
            }
        };
        View.OnAttachStateChangeListener attachListener = new View.OnAttachStateChangeListener() {
            private ViewTreeObserver attachedObserver;

            @Override
            public void onViewAttachedToWindow(View attached) {
                ViewTreeObserver observer = attached.getViewTreeObserver();
                if (observer.isAlive() && attachedObserver != observer) {
                    if (attachedObserver != null && attachedObserver.isAlive()) {
                        attachedObserver.removeOnPreDrawListener(preDraw);
                    }
                    observer.addOnPreDrawListener(preDraw);
                    attachedObserver = observer;
                }
            }

            @Override
            public void onViewDetachedFromWindow(View detached) {
                if (attachedObserver != null && attachedObserver.isAlive()) {
                    attachedObserver.removeOnPreDrawListener(preDraw);
                }
                attachedObserver = null;
                ViewTreeObserver observer = detached.getViewTreeObserver();
                if (observer.isAlive()) {
                    observer.removeOnPreDrawListener(preDraw);
                }
                trackedPositions.remove(detached);
                detached.removeOnAttachStateChangeListener(this);
            }
        };
        view.addOnAttachStateChangeListener(attachListener);
        if (view.isAttachedToWindow()) {
            attachListener.onViewAttachedToWindow(view);
        }
    }

    private static final class AppListDrawable extends DrawableWrapper {
        private static final Paint DIVIDER_TINT = new Paint();
        static {
            DIVIDER_TINT.setColorFilter(new PorterDuffColorFilter(0x26FFFFFF, PorterDuff.Mode.SRC_IN));
        }

        private final Function<View, LockWallpaper> wallpaper;
        private final AppListPiece piece;
        private View decorationOwner;

        AppListDrawable(Drawable original, Function<View, LockWallpaper> wallpaper, AppListPiece piece) {
            super(original);
            this.wallpaper = wallpaper;
            this.piece = piece;
        }

        @Override
        public void draw(Canvas canvas) {
            Drawable.Callback owner = getCallback();
            while (owner instanceof Drawable wrapper) {
                owner = wrapper.getCallback();
            }
            View view = decorationOwner != null ? decorationOwner : owner instanceof View host ? host : null;
            if (view != null && !getBounds().isEmpty()) {
                LockWallpaper follow = wallpaper.apply(view);
                if (piece == AppListPiece.DIVIDER && appListCardsActive(view, follow)
                        && follow.pageWallpaperReady()) {
                    follow.observeView(view);
                    Rect bounds = getBounds();
                    int save = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, DIVIDER_TINT);
                    try {
                        super.draw(canvas);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                    return;
                }
                if (piece != AppListPiece.DIVIDER && appListCardsActive(view, follow)) {
                    CardListRenderer.APP_LIST_OUTLINE.setEmpty();
                    getDrawable().getOutline(CardListRenderer.APP_LIST_OUTLINE);
                    float radius = CardListRenderer.APP_LIST_OUTLINE.getRadius();
                    CardListRenderer.drawAppListSurface(view, canvas, follow, getBounds(), radius,
                            piece.topRounded, piece.bottomRounded);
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

    private static final class CardDrawable extends DrawableWrapper {
        private static boolean drawingMask;
        private final LockWallpaper wallpaper;
        private final boolean flatFill;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mask = new Paint();
        private final Outline outline = new Outline();
        private final Rect shape = new Rect();
        private final WeakHashMap<View, int[]> trackedPositions = new WeakHashMap<>();
        private LockScreenGlass.Surface glass;

        CardDrawable(Drawable original, LockWallpaper wallpaper, boolean flatFill) {
            super(original);
            this.wallpaper = wallpaper;
            this.flatFill = flatFill;
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        }

        @Override
        public void draw(Canvas canvas) {
            if (drawingMask) {
                super.draw(canvas);
                return;
            }
            int mode = wallpaper.cardMode();
            Rect bounds = getBounds();
            if (!DarkOverlayAppearance.ready(wallpaper, false) || bounds.isEmpty()) {
                super.draw(canvas);
                return;
            }
            Drawable.Callback owner = getCallback();
            while (owner instanceof Drawable wrapper) {
                owner = wrapper.getCallback();
            }
            if (!(owner instanceof View view)) {
                super.draw(canvas);
                return;
            }
            boolean flat = flatFill || !hasStandaloneArtwork(view);
            if (!flat && mode == SurfaceOptions.FLAT_GLASS) {
                trackWindowScroll(view, trackedPositions, wallpaper);
                outline.setEmpty();
                Drawable inner = getDrawable();
                if (inner != null) {
                    inner.getOutline(outline);
                }
                boolean hasRect = outline.getRect(shape) && !shape.isEmpty();
                float radius = outline.getRadius();
                if (!hasRect || radius <= 0f) {
                    ViewOutlineProvider provider = view.getOutlineProvider();
                    if (provider != null) {
                        outline.setEmpty();
                        provider.getOutline(view, outline);
                        if (!hasRect && outline.getRect(shape) && !shape.isEmpty()) {
                            hasRect = true;
                        }
                        if (radius <= 0f && outline.getRadius() > 0f) {
                            radius = outline.getRadius();
                        }
                    }
                }
                if (radius <= 0f) {
                    radius = resolveDrawableCornerRadius(inner);
                }
                if (radius <= 0f) {
                    radius = 18f * view.getResources().getDisplayMetrics().density;
                }
                Rect target = hasRect && shape.intersect(bounds) && !shape.isEmpty() ? shape : bounds;
                radius = Math.min(radius, Math.min(target.width(), target.height()) * 0.5f);
                drawCardSurface(canvas, view, target, null, wallpaper, glass, fill, 0f, 0f, radius);
                return;
            }
            int save = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
            try {
                drawingMask = true;
                try {
                    super.draw(canvas);
                } finally {
                    drawingMask = false;
                }
                int clipped = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, mask);
                try {
                    if (flat) {
                        fill.setColor(CardListRenderer.cardFillColor(view, wallpaper,
                                CardListRenderer.SETTINGS_CARD_FILL, CardListRenderer.SETTINGS_CARD_PRESSED_FILL));
                        canvas.drawRect(bounds, fill);
                        if (SurfaceOptions.isGlass(mode)) {
                            LiquidGlass.drawGlassGrain(canvas, bounds, null, 255);
                        }
                        return;
                    }
                    if (mode == SurfaceOptions.GLASS) {
                        trackWindowScroll(view, trackedPositions, wallpaper);
                        if (glass == null) {
                            glass = new LockScreenGlass.Surface(view);
                        }
                        outline.setEmpty();
                        getDrawable().getOutline(outline);
                        glass.setBounds(outline.getRect(shape) ? shape : bounds);
                    }
                    float radius = outline.getRadius();
                    if (radius <= 0f) {
                        radius = 18f * view.getResources().getDisplayMetrics().density;
                    }
                    drawCardSurface(canvas, view, bounds, null, wallpaper, glass, fill, 0f, 0f, radius);
                } finally {
                    canvas.restoreToCount(clipped);
                }
            } finally {
                canvas.restoreToCount(save);
            }
        }

        private static float resolveDrawableCornerRadius(Drawable drawable) {
            Drawable current = drawable;
            for (int depth = 0; current != null && depth < 4; depth++) {
                if (current instanceof GradientDrawable gradient) {
                    float r = gradient.getCornerRadius();
                    if (r > 0f) {
                        return r;
                    }
                    float[] radii = gradient.getCornerRadii();
                    if (radii != null) {
                        float max = 0f;
                        for (float v : radii) {
                            if (v > max) {
                                max = v;
                            }
                        }
                        if (max > 0f) {
                            return max;
                        }
                    }
                    return 0f;
                }
                if (current instanceof DrawableWrapper wrapper) {
                    current = wrapper.getDrawable();
                } else {
                    break;
                }
            }
            return 0f;
        }

        @Override
        public ConstantState getConstantState() {
            return null;
        }
    }

    private static final class CardListRenderer {
        private static final int SETTINGS_CARD_FILL = 0x1FFFFFFF;
        private static final int SETTINGS_CARD_PRESSED_FILL = 0x33FFFFFF;
        private static final int GLASS_PRESSED_OVERLAY = 0x18FFFFFF;
        private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final Rect BOUNDS = new Rect();
        private static final RectF FALLBACK_RECT = new RectF();
        private static final Outline APP_LIST_OUTLINE = new Outline();
        private static final Path FALLBACK_PATH = new Path();
        private static final Rect VIRTUAL_BOUNDS = new Rect();
        private static final Region PATH_REGION = new Region();
        private static final Region PATH_CLIP = new Region();
        private static final float[] LIQUID_CORNERS = new float[4];
        private static final float[] RADII = new float[8];
        private static final ConcurrentHashMap<Class<?>, CardListHandles> HANDLES = new ConcurrentHashMap<>();
        private static final ConcurrentHashMap<String, int[]> COUI_CARD_ATTRS = new ConcurrentHashMap<>();
        private static final TypedValue THEME_COLOR_VALUE = new TypedValue();
        private static final WeakHashMap<View, LockScreenGlass.Surface> GLASS_SURFACES = new WeakHashMap<>();
        private static final WeakHashMap<View, int[]> GLASS_POSITIONS = new WeakHashMap<>();

        static void drawSearchCard(View view, Canvas canvas, LockWallpaper follow,
                boolean topRounded, boolean bottomRounded) {
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            float radius = 0f;
            Drawable background = view.getBackground();
            if (background != null) {
                APP_LIST_OUTLINE.setEmpty();
                background.getOutline(APP_LIST_OUTLINE);
                radius = APP_LIST_OUTLINE.getRadius();
            }
            drawAppListSurface(view, canvas, follow, BOUNDS, radius, topRounded, bottomRounded);
        }

        static boolean drawAppListRow(View view, Canvas canvas, LockWallpaper follow) {
            Drawable background = view.getBackground();
            if (background instanceof AppListDrawable || isPreferenceCategoryHeader(view)
                    || view.getWidth() <= 0 || view.getHeight() <= 0
                    || !appListCardsActive(view, follow)) {
                return false;
            }
            boolean top = true;
            boolean bottom = true;
            float radius = 0f;
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            if (isCardListView(view)) {
                CardListHandles handles = resolve(view);
                int margin = Math.min(Math.max(0, handles.marginHorizontal(view)), view.getWidth() / 2);
                BOUNDS.inset(margin, 0);
                top = handles.topRounded(view);
                bottom = handles.bottomRounded(view);
                radius = handles.radius(view);
                Path layoutPath = handles.layoutPath(view);
                if (layoutPath != null && !layoutPath.isEmpty()
                        && (!handles.hasTopRoundedField() || !handles.hasBottomRoundedField())) {
                    PATH_CLIP.set(BOUNDS);
                    PATH_REGION.setPath(layoutPath, PATH_CLIP);
                    int probe = Math.max(1, Math.min(2, Math.min(BOUNDS.width(), BOUNDS.height()) / 4));
                    if (!handles.hasTopRoundedField()) {
                        top = !PATH_REGION.contains(BOUNDS.left + probe, BOUNDS.top + probe)
                                && !PATH_REGION.contains(BOUNDS.right - 1 - probe, BOUNDS.top + probe);
                    }
                    if (!handles.hasBottomRoundedField()) {
                        bottom = !PATH_REGION.contains(BOUNDS.left + probe, BOUNDS.bottom - 1 - probe)
                                && !PATH_REGION.contains(BOUNDS.right - 1 - probe, BOUNDS.bottom - 1 - probe);
                    }
                }
            } else if (background != null) {
                APP_LIST_OUTLINE.setEmpty();
                background.getOutline(APP_LIST_OUTLINE);
                radius = APP_LIST_OUTLINE.getRadius();
                boolean preferenceRow = view.getParent() instanceof View parent
                        && (isViewType(parent, "androidx.recyclerview.widget.RecyclerView")
                            || parent instanceof android.widget.ListView)
                        && view.findViewById(android.R.id.title) != null;
                if (!isViewType(view, "com.coui.appcompat.cardview.COUICardView")
                        && !preferenceRow) {
                    return false;
                }
            } else {
                return false;
            }
            if (BOUNDS.isEmpty()) {
                return false;
            }
            drawAppListSurface(view, canvas, follow, BOUNDS, radius, top, bottom);
            return true;
        }

        private static boolean isViewType(View view, String name) {
            for (Class<?> type = view.getClass(); type != null && type != View.class; type = type.getSuperclass()) {
                if (name.equals(type.getName())) {
                    return true;
                }
            }
            return false;
        }

        static void drawLiquidCard(View view, Canvas canvas, LockWallpaper follow, Rect bounds, Path shape,
                float corner, boolean topRounded, boolean bottomRounded, boolean pressed) {
            float density = view.getResources().getDisplayMetrics().density;
            int ext = Math.round(28f * density);
            VIRTUAL_BOUNDS.set(bounds.left,
                    topRounded ? bounds.top : bounds.top - ext,
                    bounds.right,
                    bottomRounded ? bounds.bottom : bounds.bottom + ext);
            float topR = topRounded ? corner : 0f;
            float bottomR = bottomRounded ? corner : 0f;
            LIQUID_CORNERS[0] = topR;
            LIQUID_CORNERS[1] = topR;
            LIQUID_CORNERS[2] = bottomR;
            LIQUID_CORNERS[3] = bottomR;
            boolean dim = follow.isWindowDimmed(view);
            boolean needRectClip = !topRounded || !bottomRounded;
            int rectSave = needRectClip ? canvas.save() : 0;
            try {
                if (needRectClip) {
                    canvas.clipRect(bounds);
                }
                boolean refracted = LiquidGlass.drawRefractedBackdrop(canvas, view, VIRTUAL_BOUNDS,
                        LIQUID_CORNERS, shape, 9f, 20f, 22f, .34f, follow.shadeGlassOpacity(255),
                        (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
                if (!refracted) {
                    int save = canvas.save();
                    try {
                        canvas.clipPath(shape);
                        follow.drawCardBackdrop(canvas, bounds, view);
                    } finally {
                        canvas.restoreToCount(save);
                    }
                }
                int tint = pressed ? 0x56162032 : 0x46101826;
                LiquidGlass.drawSpecularOverlay(canvas, view, VIRTUAL_BOUNDS, LIQUID_CORNERS,
                        shape, true, !refracted, 255, tint);
            } finally {
                if (needRectClip) {
                    canvas.restoreToCount(rectSave);
                }
            }
        }

        static void drawChipLiquid(View view, Canvas canvas, LockWallpaper follow, boolean active) {
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            float radius = view.getHeight() * .5f;
            Path shape = roundedPath(radius, radius);
            follow.observeView(view);
            drawLiquidCard(view, canvas, follow, BOUNDS, shape, radius, true, true, active);
        }

        static void drawAppListSurface(View view, Canvas canvas, LockWallpaper follow, Rect bounds, float radius,
                boolean topRounded, boolean bottomRounded) {
            float density = view.getResources().getDisplayMetrics().density;
            BOUNDS.set(bounds);
            float edge = radius > 0f ? radius : 18f * density;
            float corner = Math.min(edge, Math.min(bounds.width(), bounds.height()) * .5f);
            Path shape = roundedPath(topRounded ? corner : 0f, bottomRounded ? corner : 0f);
            follow.observeView(view);
            FILL.setColor(cardFillColor(view, follow, SETTINGS_CARD_FILL, SETTINGS_CARD_PRESSED_FILL));
            canvas.drawPath(shape, FILL);
            if (SurfaceOptions.isGlass(follow.cardMode())) {
                LiquidGlass.drawGlassGrain(canvas, bounds, shape, 255);
            }
        }

        static boolean draw(View view, Canvas canvas, LockWallpaper follow, boolean useSurfaceColor) {
            if (!canDrawCard(view, follow)) {
                return false;
            }
            CardListHandles resolved = resolve(view);
            int margin = Math.max(0, resolved.marginHorizontal(view));
            int left = Math.min(margin, view.getWidth() / 2);
            int right = Math.max(left, view.getWidth() - margin);
            BOUNDS.set(left, 0, right, view.getHeight());
            if (BOUNDS.isEmpty()) {
                return false;
            }
            boolean topRounded = resolved.topRounded(view);
            boolean bottomRounded = resolved.bottomRounded(view);
            float edge = view.getResources().getDisplayMetrics().density;
            float radius = resolved.radius(view);
            if (radius <= 0f) {
                radius = 18f * edge;
            }
            Path shape = resolved.layoutPath(view);
            if (shape != null && !shape.isEmpty()
                    && (!resolved.hasTopRoundedField() || !resolved.hasBottomRoundedField())) {
                PATH_CLIP.set(BOUNDS);
                PATH_REGION.setPath(shape, PATH_CLIP);
                int probe = Math.max(1, Math.min(2, Math.min(BOUNDS.width(), BOUNDS.height()) / 4));
                if (!resolved.hasTopRoundedField()) {
                    topRounded = !PATH_REGION.contains(BOUNDS.left + probe, BOUNDS.top + probe)
                            && !PATH_REGION.contains(BOUNDS.right - 1 - probe, BOUNDS.top + probe);
                }
                if (!resolved.hasBottomRoundedField()) {
                    bottomRounded = !PATH_REGION.contains(BOUNDS.left + probe, BOUNDS.bottom - 1 - probe)
                            && !PATH_REGION.contains(BOUNDS.right - 1 - probe, BOUNDS.bottom - 1 - probe);
                }
            }
            if (shape == null || shape.isEmpty()) {
                shape = roundedPath(topRounded ? radius : 0f, bottomRounded ? radius : 0f);
            }
            follow.observeView(view);
            boolean solidMode = useSurfaceColor || follow.cardMode() == SurfaceOptions.COLOR
                    || !follow.pageWallpaperReady();
            int fillColor = solidMode
                    ? cardFillColor(view, follow, SETTINGS_CARD_FILL, SETTINGS_CARD_PRESSED_FILL)
                    : (view.isPressed() ? SETTINGS_CARD_PRESSED_FILL : SETTINGS_CARD_FILL);
            float highlight = highlightFraction(view, resolved);
            if (highlight > 0.001f) {
                fillColor = applyHighlight(fillColor, highlight, solidMode);
            }
            drawFlatFill(canvas, shape, fillColor, SurfaceOptions.isGlass(follow.cardMode()));
            return true;
        }

        static boolean drawStandaloneCardListSurface(View view, Canvas canvas, LockWallpaper follow,
                float fallbackRadius) {
            CardListHandles handles = resolve(view);
            int margin = Math.min(Math.max(0, handles.marginHorizontal(view)), view.getWidth() / 2);
            BOUNDS.set(margin, 0, view.getWidth() - margin, view.getHeight());
            if (BOUNDS.isEmpty()) {
                return false;
            }
            float radius = handles.radius(view);
            radius = Math.min(radius > 0f ? radius : fallbackRadius,
                    Math.min(BOUNDS.width(), BOUNDS.height()) / 2f);
            drawSurface(view, canvas, follow, roundedPath(radius, radius), radius);
            return true;
        }

        static void drawIconCardSurface(View view, Canvas canvas, LockWallpaper follow) {
            float radius = 0f;
            Drawable background = view.getBackground();
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            if (background != null) {
                APP_LIST_OUTLINE.setEmpty();
                background.getOutline(APP_LIST_OUTLINE);
                if (APP_LIST_OUTLINE.getRect(BOUNDS)
                        && BOUNDS.intersect(0, 0, view.getWidth(), view.getHeight())) {
                    radius = APP_LIST_OUTLINE.getRadius();
                } else {
                    BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
                }
            }
            if (radius <= 0f) {
                radius = 18f * view.getResources().getDisplayMetrics().density;
            }
            radius = Math.min(radius, Math.min(BOUNDS.width(), BOUNDS.height()) / 2f);
            drawSurface(view, canvas, follow, roundedPath(radius, radius), radius);
        }

        static void drawMessageCardSurface(View view, Canvas canvas, LockWallpaper follow) {
            float radius = 0f;
            Drawable background = view.getBackground();
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            if (background != null) {
                APP_LIST_OUTLINE.setEmpty();
                background.getOutline(APP_LIST_OUTLINE);
                if (APP_LIST_OUTLINE.getRect(BOUNDS)
                        && BOUNDS.intersect(0, 0, view.getWidth(), view.getHeight())) {
                    radius = APP_LIST_OUTLINE.getRadius();
                } else {
                    BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
                }
            }
            if (radius <= 0f) {
                radius = 18f * view.getResources().getDisplayMetrics().density;
            }
            radius = Math.min(radius, Math.min(BOUNDS.width(), BOUNDS.height()) / 2f);
            Path shape = roundedPath(radius, radius);
            follow.observeView(view);
            if (follow.cardMode() == SurfaceOptions.GLASS && follow.supportsGlassSampling()) {
                drawLiquidCard(view, canvas, follow, BOUNDS, shape, radius, true, true, view.isPressed());
                return;
            }
            if (follow.cardMode() == SurfaceOptions.FLAT_GLASS && follow.supportsGlassSampling()) {
                LiquidGlass.setUniformRadius(LIQUID_CORNERS, radius);
                boolean dim = follow.isWindowDimmed(view);
                LiquidGlass.drawFlatGlassBackdrop(canvas, view, BOUNDS, LIQUID_CORNERS, shape,
                        follow.shadeGlassOpacity(255),
                        (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
                LiquidGlass.drawFlatGlassOverlay(canvas, view, BOUNDS, LIQUID_CORNERS, shape, 255, view.isPressed());
                return;
            }
            drawFlatFill(canvas, shape, (follow.cardMode() == SurfaceOptions.COLOR || !follow.hasCustomPageBackdrop())
                    ? cardFillColor(view, follow, SETTINGS_CARD_FILL, SETTINGS_CARD_PRESSED_FILL)
                    : view.isPressed() ? SETTINGS_CARD_PRESSED_FILL : SETTINGS_CARD_FILL,
                    SurfaceOptions.isGlass(follow.cardMode()));
        }

        static boolean drawRoundedCard(View view, Canvas canvas, LockWallpaper follow, float radiusDp) {
            if (!canDrawCard(view, follow) || !(radiusDp > 0f) || isCardListView(view)) {
                return false;
            }
            float radiusPx = radiusDp * view.getResources().getDisplayMetrics().density;
            Path shape = roundedCardPathPx(view, radiusPx);
            if (hasStandaloneArtwork(view)) {
                drawSurface(view, canvas, follow, shape, radiusPx);
            } else {
                follow.observeView(view);
                drawFlatFill(canvas, shape, cardFillColor(view, follow, SETTINGS_CARD_FILL, SETTINGS_CARD_PRESSED_FILL),
                        SurfaceOptions.isGlass(follow.cardMode()));
            }
            return true;
        }

        private static Path roundedCardPath(View view, float radiusDp) {
            return roundedCardPathPx(view, radiusDp * view.getResources().getDisplayMetrics().density);
        }

        private static Path roundedCardPathPx(View view, float radiusPx) {
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            return roundedPath(radiusPx, radiusPx);
        }

        private static boolean canDrawCard(View view, LockWallpaper follow) {
            return DarkOverlayAppearance.ready(follow, false)
                    && view.getWidth() > 0 && view.getHeight() > 0 && isApplicationCardHost(view);
        }

        private static void drawSurface(View view, Canvas canvas, LockWallpaper follow, Path shape) {
            drawSurface(view, canvas, follow, shape, 0f);
        }

        private static void drawSurface(View view, Canvas canvas, LockWallpaper follow, Path shape,
                float cornerRadius) {
            follow.observeView(view);
            boolean liquid = follow.cardMode() == SurfaceOptions.GLASS;
            LockScreenGlass.Surface glass = null;
            if (liquid) {
                glass = GLASS_SURFACES.computeIfAbsent(view, LockScreenGlass.Surface::new);
                trackWindowScroll(view, GLASS_POSITIONS, follow);
            }
            drawCardSurface(canvas, view, BOUNDS, shape, follow, glass, FILL, 0f, 0f, cornerRadius);
        }

        static boolean drawFlatOption(View view, Canvas canvas, LockWallpaper follow, float topDp, float bottomDp) {
            if (!canDrawCard(view, follow)) {
                return false;
            }
            follow.observeView(view);
            float density = view.getResources().getDisplayMetrics().density;
            BOUNDS.set(0, 0, view.getWidth(), view.getHeight());
            drawFlatFill(canvas, roundedPath(topDp * density, bottomDp * density),
                    (follow.cardMode() == SurfaceOptions.COLOR || !follow.pageWallpaperReady())
                            ? cardFillColor(view, follow, SETTINGS_CARD_FILL, SETTINGS_CARD_PRESSED_FILL)
                            : view.isPressed() ? SETTINGS_CARD_PRESSED_FILL : SETTINGS_CARD_FILL,
                    SurfaceOptions.isGlass(follow.cardMode()));
            return true;
        }

        static boolean drawRounded(View view, Canvas canvas, LockWallpaper follow,
                float topDp, float bottomDp, int glassFill, int glassPressedFill) {
            return drawRounded(view, canvas, follow, topDp, bottomDp, glassFill, glassPressedFill, false);
        }

        static boolean drawRounded(View view, Canvas canvas, LockWallpaper follow,
                float topDp, float bottomDp, int glassFill, int glassPressedFill, boolean frosted) {
            if (!DarkOverlayAppearance.ready(follow, false)
                    || view.getWidth() <= 0 || view.getHeight() <= 0) {
                return false;
            }
            int width = view.getWidth();
            int height = view.getHeight();
            float density = view.getResources().getDisplayMetrics().density;
            BOUNDS.set(0, 0, width, height);
            Path shape = roundedPath(Math.max(0f, topDp * density), Math.max(0f, bottomDp * density));
            follow.observeView(view);
            int fillColor = cardFillColor(view, follow, glassFill, glassPressedFill);
            if (frosted && SurfaceOptions.isGlass(follow.cardMode())) {
                drawFrostedCard(view, canvas, follow, BOUNDS, shape, fillColor, 150);
                return true;
            }
            drawFlatFill(canvas, shape, fillColor, SurfaceOptions.isGlass(follow.cardMode()));
            return true;
        }

        private static void drawFlatFill(Canvas canvas, Path shape, int fillColor, boolean glassGrain) {
            FILL.setColor(fillColor);
            canvas.drawPath(shape, FILL);
            if (glassGrain) {
                LiquidGlass.drawGlassGrain(canvas, BOUNDS, shape, 255);
            }
        }

        private static Path roundedPath(float top, float bottom) {
            return roundedPath(BOUNDS, top, bottom);
        }

        private static Path roundedPath(Rect bounds, float top, float bottom) {
            RADII[0] = RADII[1] = RADII[2] = RADII[3] = top;
            RADII[4] = RADII[5] = RADII[6] = RADII[7] = bottom;
            FALLBACK_RECT.set(bounds);
            FALLBACK_PATH.reset();
            FALLBACK_PATH.addRoundRect(FALLBACK_RECT, RADII, Path.Direction.CW);
            return FALLBACK_PATH;
        }

        private static final Paint FROSTED_RIM = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final WeakHashMap<View, int[]> FROSTED_POSITIONS = new WeakHashMap<>();

        static void drawFrostedCard(View view, Canvas canvas, LockWallpaper follow,
                Rect bounds, Path shape, int fillColor, int backdropOpacity) {
            follow.observeView(view);
            trackWindowScroll(view, FROSTED_POSITIONS, follow);
            int save = canvas.save();
            try {
                canvas.clipPath(shape);
                follow.drawFrostedCardBackdrop(canvas, bounds, view, backdropOpacity);
                FILL.setColor(fillColor);
                canvas.drawRect(bounds, FILL);
                LiquidGlass.drawGlassGrain(canvas, bounds, null, 255);
                FROSTED_RIM.setStyle(Paint.Style.STROKE);
                FROSTED_RIM.setStrokeWidth(view.getResources().getDisplayMetrics().density);
                FROSTED_RIM.setColor(0x35FFFFFF);
                canvas.drawPath(shape, FROSTED_RIM);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        private static int cardFillColor(View view, LockWallpaper follow, int glassFill, int glassPressedFill) {
            if (follow.cardMode() == SurfaceOptions.COLOR) {
                boolean night = ThemeBackgrounds.systemNight(view.getResources());
                SurfacePalette palette = follow.surfacePalette(night);
                return view.isPressed() ? palette.cardPressed() : palette.cardFill();
            }
            if (!follow.hasCustomPageBackdrop()) {
                float[] hsv = new float[3];
                Color.colorToHSV(follow.surfaceColor(), hsv);
                if (hsv[1] >= 0.05f) {
                    hsv[1] = Math.min(1f, Math.max(hsv[1] * 0.85f, 0.24f));
                }
                hsv[2] = Math.min(hsv[2] * 0.56f, 0.46f);
                int rgb = Color.HSVToColor(hsv) & 0x00FFFFFF;
                return (view.isPressed() ? 0xCC000000 : 0xB8000000) | rgb;
            }
            return view.isPressed() ? glassPressedFill : glassFill;
        }

        private static float highlightFraction(View view, CardListHandles handles) {
            if (!handles.hasCardBackgroundColorField()) {
                return 0f;
            }
            int current = handles.cardBackgroundColor(view);
            if (current == 0) {
                return 0f;
            }
            Context context = view.getContext();
            if (context == null) {
                return 0f;
            }
            String pkg = context.getPackageName();
            int[] attrs = COUI_CARD_ATTRS.computeIfAbsent(pkg != null ? pkg : "", p -> {
                Resources res = context.getResources();
                return new int[] {
                        res.getIdentifier("couiColorCardBackground", "attr", p),
                        res.getIdentifier("couiColorCardPressed", "attr", p)
                };
            });
            int normal = resolveThemeColor(context, attrs[0]);
            if (normal == 0 || current == normal) {
                return 0f;
            }
            int pressed = resolveThemeColor(context, attrs[1]);
            if (pressed == 0 || pressed == normal) {
                return 0f;
            }
            int da = Color.alpha(pressed) - Color.alpha(normal);
            int dr = Color.red(pressed) - Color.red(normal);
            int dg = Color.green(pressed) - Color.green(normal);
            int db = Color.blue(pressed) - Color.blue(normal);
            long denom = (long) da * da + (long) dr * dr + (long) dg * dg + (long) db * db;
            if (denom <= 0L) {
                return 0f;
            }
            int ca = Color.alpha(current) - Color.alpha(normal);
            int cr = Color.red(current) - Color.red(normal);
            int cg = Color.green(current) - Color.green(normal);
            int cb = Color.blue(current) - Color.blue(normal);
            long dot = (long) ca * da + (long) cr * dr + (long) cg * dg + (long) cb * db;
            if (dot <= 0L) {
                return 0f;
            }
            return Math.min(1f, (float) dot / (float) denom);
        }

        private static int resolveThemeColor(Context context, int attrId) {
            if (attrId == 0) {
                return 0;
            }
            TypedValue tv = THEME_COLOR_VALUE;
            if (!context.getTheme().resolveAttribute(attrId, tv, true)) {
                return 0;
            }
            if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return tv.data;
            }
            if (tv.resourceId != 0) {
                try {
                    return context.getColor(tv.resourceId);
                } catch (Resources.NotFoundException ignored) {
                }
            }
            return 0;
        }

        private static int applyHighlight(int baseFill, float highlight, boolean solidMode) {
            if (!solidMode) {
                int baseAlpha = Color.alpha(baseFill);
                int targetAlpha = Math.max(baseAlpha, 0x66);
                int alpha = baseAlpha + Math.round((targetAlpha - baseAlpha) * highlight);
                return (alpha << 24) | (baseFill & 0x00FFFFFF);
            }
            int a = Color.alpha(baseFill);
            int r = Color.red(baseFill);
            int g = Color.green(baseFill);
            int b = Color.blue(baseFill);
            int lum = (r * 299 + g * 587 + b * 114) / 1000;
            int overlayRgb = lum < 140 ? 255 : 0;
            float weight = (lum < 140 ? 0.30f : 0.20f) * highlight;
            int outR = Math.round(r + (overlayRgb - r) * weight);
            int outG = Math.round(g + (overlayRgb - g) * weight);
            int outB = Math.round(b + (overlayRgb - b) * weight);
            return Color.argb(a, outR, outG, outB);
        }

        private static CardListHandles resolve(View view) {
            return HANDLES.computeIfAbsent(view.getClass(), cls -> new CardListHandles(
                    optionalMethod(cls, "getLayoutPath"),
                    optionalMethod(cls, "getMarginHorizontal"),
                    optionalMethod(cls, "getRadius"),
                    optionalBooleanField(cls, "mTopRounded"),
                    optionalBooleanField(cls, "mBottomRounded"),
                    optionalIntField(cls, "mCardBackgroundColor")));
        }

        private static Method optionalMethod(Class<?> owner, String name) {
            for (Class<?> type = owner; type != null && type != ViewGroup.class && type != View.class;
                    type = type.getSuperclass()) {
                try {
                    Method method = type.getDeclaredMethod(name);
                    method.setAccessible(true);
                    return method;
                } catch (NoSuchMethodException unavailable) {
                    // Walk up custom card superclasses.
                }
            }
            return null;
        }

        private static Field optionalBooleanField(Class<?> owner, String name) {
            for (Class<?> type = owner; type != null && type != ViewGroup.class && type != View.class;
                    type = type.getSuperclass()) {
                try {
                    Field candidate = field(type, name);
                    if (candidate.getType() == boolean.class || candidate.getType() == Boolean.class) {
                        return candidate;
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }
            return null;
        }

        private static Field optionalIntField(Class<?> owner, String name) {
            for (Class<?> type = owner; type != null && type != ViewGroup.class && type != View.class;
                    type = type.getSuperclass()) {
                try {
                    Field candidate = field(type, name);
                    if (candidate.getType() == int.class || candidate.getType() == Integer.class) {
                        return candidate;
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }
            return null;
        }

        private record CardListHandles(Method getLayoutPath, Method getMarginHorizontal, Method getRadius,
                Field topRoundedField, Field bottomRoundedField, Field cardBackgroundColorField) {
            boolean hasTopRoundedField() {
                return topRoundedField != null;
            }

            boolean hasBottomRoundedField() {
                return bottomRoundedField != null;
            }

            boolean hasCardBackgroundColorField() {
                return cardBackgroundColorField != null;
            }

            int cardBackgroundColor(View view) {
                if (cardBackgroundColorField == null) {
                    return 0;
                }
                try {
                    return cardBackgroundColorField.get(view) instanceof Integer value ? value : 0;
                } catch (IllegalAccessException | RuntimeException ignored) {
                    return 0;
                }
            }

            boolean topRounded(View view) {
                return rounded(topRoundedField, view);
            }

            boolean bottomRounded(View view) {
                return rounded(bottomRoundedField, view);
            }

            private static boolean rounded(Field field, View view) {
                try {
                    return field == null || !(field.get(view) instanceof Boolean value) || value;
                } catch (IllegalAccessException | RuntimeException ignored) {
                    return true;
                }
            }

            Path layoutPath(View view) {
                if (getLayoutPath == null) {
                    return null;
                }
                try {
                    return getLayoutPath.invoke(view) instanceof Path path ? path : null;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    return null;
                }
            }

            int marginHorizontal(View view) {
                if (getMarginHorizontal == null) {
                    return 0;
                }
                try {
                    return getMarginHorizontal.invoke(view) instanceof Integer value ? value : 0;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    return 0;
                }
            }

            float radius(View view) {
                if (getRadius == null) {
                    return 0f;
                }
                try {
                    return getRadius.invoke(view) instanceof Float value ? value : 0f;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    return 0f;
                }
            }
        }
    }

    private static final class CardFooter extends DrawableWrapper {
        private final LockWallpaper wallpaper;
        private final boolean gradient;
        private final Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastColor;
        private int lastTop = Integer.MIN_VALUE;
        private int lastBottom = Integer.MIN_VALUE;

        CardFooter(Drawable original, LockWallpaper wallpaper, boolean gradient) {
            super(original);
            this.wallpaper = wallpaper;
            this.gradient = gradient;
        }

        @Override
        public void draw(Canvas canvas) {
            int mode = wallpaper.cardMode();
            if (SurfaceOptions.isGlass(mode)) {
                return;
            }
            if (mode == SurfaceOptions.COLOR) {
                Rect bounds = getBounds();
                if (bounds.isEmpty()) {
                    return;
                }
                boolean night = getCallback() instanceof View view
                        && ThemeBackgrounds.systemNight(view.getResources());
                int surfaceColor = wallpaper.surfacePalette(night).cardComposite();
                if (gradient) {
                    if (surfaceColor != lastColor || bounds.top != lastTop || bounds.bottom != lastBottom) {
                        lastColor = surfaceColor;
                        lastTop = bounds.top;
                        lastBottom = bounds.bottom;
                        gradientPaint.setShader(new LinearGradient(0f, bounds.top, 0f, bounds.bottom,
                                surfaceColor & 0x00ffffff, surfaceColor, Shader.TileMode.CLAMP));
                    }
                    canvas.drawRect(bounds, gradientPaint);
                } else {
                    Drawable wrapped = getDrawable();
                    if (wrapped != null) {
                        wrapped.setColorFilter(new PorterDuffColorFilter(surfaceColor, PorterDuff.Mode.SRC_IN));
                        try {
                            super.draw(canvas);
                        } finally {
                            wrapped.clearColorFilter();
                        }
                    }
                }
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
