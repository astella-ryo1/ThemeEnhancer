package io.github.notificationglass;

import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import org.json.JSONArray;
import org.json.JSONException;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class BusinessHallAppearance {
    private static final int MAIN_WEB_CONTAINER = 0x7f0b00f3;
    private static final int BUSINESS_HALL_SHELL = 0x7f0b00f5;
    private static final int BUSINESS_SIM_INFO = 0x7f0b00f6;
    private static final int ROOT_VIEW = 0x7f0b05ea;
    private static final int APP_BAR = 0x7f0b009e;
    private static final int APP_BAR_BLUR = 0x7f0b00cb;
    private static final String SIM_PILL_LAYER = "ngBhSimPillLayer";

    static void install(Supplier<LockWallpaper> wallpaper) throws ReflectiveOperationException {
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(WebView.class, "onDraw", Canvas.class),
                new XC_MethodHook() {
                    private final WeakHashMap<WebView, State> states = new WeakHashMap<>();
                    private final WeakHashMap<WebView, Drawable> backgrounds = new WeakHashMap<>();
                    private final WeakHashMap<WebView, String> reported = new WeakHashMap<>();
                    private final WeakHashMap<WebView, Integer> lastOffYs = new WeakHashMap<>();
                    private String script;

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        WebView web = (WebView) param.thisObject;
                        LockWallpaper follow = wallpaper.get();
                        if (follow == null || !web.isShown()) return;
                        View host = pageHost(web);
                        State before = states.get(web);
                        if (host == null && before == null) return;
                        follow.observeView(web);

                        String page = web.getUrl();
                        int cards = host == null ? SurfaceOptions.DEFAULT : follow.cardMode();
                        int background = host == null ? SurfaceOptions.DEFAULT : follow.backgroundMode();
                        int accent = follow.surfaceColor();
                        MaterialParams mp = MaterialParams.current();
                        int glassBlur = mp.glassBlur();
                        int glassSpecular = mp.glassSpecular();
                        int glassTint = mp.glassTint();
                        int glassGrain = mp.glassGrain();
                        int transparency = follow.params().transparency();
                        long now = SystemClock.uptimeMillis();
                        if (page == null || before == null && cards == SurfaceOptions.DEFAULT
                                && background == SurfaceOptions.DEFAULT) return;
                        boolean useNativeBackground = host != null && follow.pageWallpaperReady();
                        String wpUri = useNativeBackground && SurfaceOptions.isGlass(cards) && glassBlur > 0
                                ? follow.webViewBlurredWallpaperDataUri(web, false, glassBlur) : "";
                        float[] geo = useNativeBackground
                                ? LockWallpaper.webViewBackdropGeometry(web)
                                : new float[]{0f, 0f, 0f, 0f};
                        int wpHash = wpUri.hashCode();
                        int wpOffYInt = Math.round(geo[1]);
                        if (before != null && page.equals(before.page()) && cards == before.cards()
                                && background == before.background() && accent == before.accent()
                                && glassBlur == before.glassBlur() && glassSpecular == before.glassSpecular()
                                && glassTint == before.glassTint() && glassGrain == before.glassGrain()
                                && transparency == before.transparency()
                                && wpHash == before.wpHash()) {
                            Integer prevY = lastOffYs.get(web);
                            if (prevY == null || prevY != wpOffYInt) {
                                lastOffYs.put(web, wpOffYInt);
                                if (!wpUri.isEmpty()) {
                                    int newY = wpOffYInt;
                                    web.post(() -> {
                                        if (web.isShown() && web.isAttachedToWindow()) {
                                            web.evaluateJavascript(
                                                    "document.documentElement.style.setProperty('--ng-wy','"
                                                            + newY + "px')",
                                                    null);
                                        }
                                    });
                                }
                            }
                            if (now - before.at() < 1000) return;
                        }
                        lastOffYs.put(web, wpOffYInt);

                        if (script == null) {
                            try (InputStream asset = web.getContext().createPackageContext("io.github.themeenhancer", 0)
                                    .getAssets().open("business-hall-appearance.js")) {
                                script = new String(asset.readAllBytes(), StandardCharsets.UTF_8);
                            } catch (IOException | PackageManager.NameNotFoundException error) {
                                XposedBridge.log(error);
                                script = "";
                            }
                        }
                        if (script.isEmpty()) return;

                        if (useNativeBackground) {
                            Drawable original = host.getBackground();
                            Drawable wrapped = follow.wrap(original, false, () -> false);
                            if (original != wrapped) host.setBackground(wrapped);
                        }
                        State request = new State(page, cards, background, accent, glassBlur, glassSpecular,
                                glassTint, glassGrain, transparency, wpHash, wpOffYInt, now);
                        states.put(web, request);
                        int pageBackground = useNativeBackground ? background : SurfaceOptions.DEFAULT;
                        String command = script + "(" + cards + "," + pageBackground + "," + accent + ","
                                + glassBlur + "," + glassSpecular + "," + glassTint + "," + glassGrain + ","
                                + transparency + "," + org.json.JSONObject.quote(wpUri) + ","
                                + Math.round(geo[0]) + "," + wpOffYInt + ","
                                + Math.round(geo[2]) + "," + Math.round(geo[3]) + ")";
                        web.post(() -> {
                            if (!web.isShown() || !web.isAttachedToWindow() || states.get(web) != request
                                    || !page.equals(web.getUrl()) || pageHost(web) != host) return;
                            if (!useNativeBackground || before != null && !page.equals(before.page())) {
                                restoreBackground(web);
                            }
                            web.evaluateJavascript(command, result -> {
                                if (!web.isShown() || !web.isAttachedToWindow() || states.get(web) != request
                                        || !page.equals(web.getUrl()) || pageHost(web) != host) return;
                                if (result == null || !result.startsWith("[")) return;
                                try {
                                    JSONArray report = new JSONArray(result);
                                    int count = report.getInt(0);
                                    boolean wallpaperReady = useNativeBackground && follow.pageWallpaperReady();
                                    if (wallpaperReady && count > 0) {
                                        if (!backgrounds.containsKey(web)) {
                                            backgrounds.put(web, web.getBackground());
                                            web.setBackgroundColor(Color.TRANSPARENT);
                                        }
                                    } else {
                                        restoreBackground(web);
                                    }
                                    String status = result + ":" + cards + ":" + wallpaperReady;
                                    if (count > 0 && !status.equals(reported.put(web, status))) {
                                        Log.i("NotificationGlass", "Business Hall cards=" + count
                                                + ", service row=" + report.getBoolean(1)
                                                + ", native wallpaper=" + wallpaperReady + ", style=" + cards);
                                    }
                                } catch (JSONException ignored) {
                                    // The document can change before the script runs.
                                }
                            });
                        });
                    }

                    private void restoreBackground(WebView web) {
                        if (!backgrounds.containsKey(web)) return;
                        Drawable original = backgrounds.remove(web);
                        web.setBackgroundColor(original instanceof ColorDrawable color ? color.getColor() : Color.WHITE);
                        web.setBackground(original);
                    }

                });
        installNativeSimPillHooks(wallpaper);
    }

    private static void installNativeSimPillHooks(Supplier<LockWallpaper> wallpaper) {
        try {
            XC_MethodHook tintBluePill = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    LockWallpaper follow = wallpaper.get();
                    int accent = ThemeColors.accent(follow);
                    if (accent < 0 || !isBusinessHallSimPill(view) || view.getWidth() <= 0 || view.getHeight() <= 0) {
                        return;
                    }
                    follow.observeView(view);
                    Canvas canvas = (Canvas) param.args[0];
                    int x = view.getScrollX();
                    int y = view.getScrollY();
                    Paint paint = ThemeColors.layerPaint(accent);
                    param.setObjectExtra(SIM_PILL_LAYER,
                            canvas.saveLayer(x, y, x + view.getWidth(), y + view.getHeight(), paint));
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getObjectExtra(SIM_PILL_LAYER) instanceof Integer saved) {
                        ((Canvas) param.args[0]).restoreToCount(saved);
                    }
                }
            };
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(View.class, "drawBackground", Canvas.class),
                    tintBluePill);
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(View.class, "onDraw", Canvas.class),
                    tintBluePill);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static boolean isBusinessHallSimPill(View view) {
        if (view == null || view instanceof WebView) {
            return false;
        }
        int id = view.getId();
        if (id == BUSINESS_SIM_INFO || "business_sim_info".equals(entryName(view))) {
            return true;
        }
        if (isInsideSimInfo(view)) {
            return true;
        }
        if (view instanceof TextView tv && isInBusinessHall(view)) {
            CharSequence cs = tv.getText();
            if (cs != null && cs.length() >= 2 && cs.length() <= 14) {
                String text = cs.toString().replace(" ", "");
                if (text.startsWith("中国电信") || text.startsWith("中国移动")
                        || text.startsWith("中国联通") || text.startsWith("中国广电")
                        || text.startsWith("电信") || text.startsWith("移动")
                        || text.startsWith("联通") || text.startsWith("广电")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isInsideSimInfo(View view) {
        for (ViewParent parent = view.getParent(); parent instanceof View p; parent = p.getParent()) {
            if (p.getId() == BUSINESS_SIM_INFO || "business_sim_info".equals(entryName(p))) {
                return true;
            }
            if (p.getId() == ROOT_VIEW) {
                return false;
            }
        }
        return false;
    }

    private static boolean isInBusinessHall(View view) {
        for (ViewParent parent = view.getParent(); parent instanceof View p; parent = p.getParent()) {
            int id = p.getId();
            if (id == MAIN_WEB_CONTAINER || id == BUSINESS_HALL_SHELL || id == BUSINESS_SIM_INFO) {
                return true;
            }
            String entry = entryName(p);
            if ("business_hall_shell_fragment_container".equals(entry)
                    || "business_hall_main_web_container".equals(entry)
                    || "business_sim_info".equals(entry)) {
                return true;
            }
        }
        return false;
    }

    private static String entryName(View view) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return "";
        }
        try {
            return view.getResources().getResourceEntryName(id);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    static boolean drawHomeAppBar(Canvas canvas, View bar, LockWallpaper wallpaper) {
        if (bar.getId() != APP_BAR || !(pageHost(bar) instanceof ViewGroup host)
                || bar.getParent() != host) return false;
        wallpaper.observeView(bar);
        HeaderBackdrop cover = host.findViewWithTag(HeaderBackdrop.class);
        if (!wallpaper.pageWallpaperReady()) {
            if (cover != null) host.post(() -> {
                if (!wallpaper.pageWallpaperReady() && cover.getParent() == host) host.removeView(cover);
            });
            return false;
        }
        if (cover == null) {
            host.post(() -> {
                if (!host.isAttachedToWindow() || bar.getParent() != host || !wallpaper.pageWallpaperReady()
                        || host.findViewWithTag(HeaderBackdrop.class) != null) return;
                HeaderBackdrop header = new HeaderBackdrop(host, bar, wallpaper);
                wallpaper.observeView(header);
                host.addView(header, host.indexOfChild(bar), new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                bar.invalidate();
            });
        } else if (!cover.bounds.isEmpty()) {
            return true;
        }
        return wallpaper.drawInWindow(canvas, bar, false);
    }

    private static View pageHost(View child) {
        boolean inHall = false;
        View coordinator = null;
        for (ViewParent parent = child.getParent(); parent instanceof View view; parent = view.getParent()) {
            int id = view.getId();
            if (id == MAIN_WEB_CONTAINER || id == BUSINESS_HALL_SHELL) inHall = true;
            if (coordinator == null && id == ROOT_VIEW && "CoordinatorLayout".equals(view.getClass().getSimpleName())) {
                coordinator = view;
            }
            if (inHall && coordinator != null) return coordinator;
        }
        return null;
    }

    private record State(String page, int cards, int background, int accent,
            int glassBlur, int glassSpecular, int glassTint, int glassGrain, int transparency,
            int wpHash, int wpOffY, long at) {}

    private static final class HeaderBackdrop extends View implements ViewTreeObserver.OnPreDrawListener {
        private final View host;
        private final View bar;
        private final LockWallpaper wallpaper;
        private final Rect bounds = new Rect();
        private final int[] ownLocation = new int[2];
        private final int[] barLocation = new int[2];
        private Drawable pageBackground;
        private boolean wallpaperReady;
        private View overlay;
        private float overlayAlpha;

        HeaderBackdrop(View host, View bar, LockWallpaper wallpaper) {
            super(host.getContext());
            this.host = host;
            this.bar = bar;
            this.wallpaper = wallpaper;
            setTag(HeaderBackdrop.class);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setWillNotDraw(false);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(this);
            overlay = host.findViewById(APP_BAR_BLUR);
            if (overlay != null) overlayAlpha = overlay.getAlpha();
            invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(this);
            if (overlay != null) overlay.setAlpha(overlayAlpha);
            super.onDetachedFromWindow();
        }

        @Override
        public boolean onPreDraw() {
            getLocationInWindow(ownLocation);
            bar.getLocationInWindow(barLocation);
            int height = Math.max(0, Math.min(getHeight(), barLocation[1] + bar.getHeight() - ownLocation[1]));
            int width = getWidth();
            Drawable background = host.getBackground();
            boolean ready = wallpaper.pageWallpaperReady();
            if (overlay != null) {
                float alpha = ready && height > 0 ? 0f : overlayAlpha;
                if (overlay.getAlpha() != alpha) overlay.setAlpha(alpha);
            }
            if (bounds.right != width || bounds.bottom != height || wallpaperReady != ready
                    || pageBackground != background) {
                bounds.set(0, 0, width, height);
                wallpaperReady = ready;
                pageBackground = background;
                invalidate();
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (bounds.isEmpty()) return;
            wallpaper.drawHallHeader(canvas, bounds, this, pageBackground);
        }
    }
}
