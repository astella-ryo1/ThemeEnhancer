package io.github.notificationglass;

import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import org.json.JSONArray;
import org.json.JSONException;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class BusinessHallAppearance {
    private static final String CONTACTS = "com.android.contacts";
    private static final String DETAIL_WEB_CONTAINER = "wv_container";
    private static final String MAIN_WEB_CONTAINER = "business_hall_main_web_container";
    private static final String BUSINESS_HALL_SHELL = "business_hall_shell_fragment_container";
    private static final String BUSINESS_SIM_INFO = "business_sim_info";
    private static final String ROOT_VIEW = "root_view";
    private static final String APP_BAR = "appbar_layout";
    private static final String APP_BAR_BLUR = "blur_overlay";
    private static final String SIM_PILL_LAYER = "ngBhSimPillLayer";

    static void install(Supplier<LockWallpaper> wallpaper) throws ReflectiveOperationException {
        class HallHook extends XC_MethodHook {
                    private final WeakHashMap<WebView, State> states = new WeakHashMap<>();
                    private final WeakHashMap<WebView, Drawable> backgrounds = new WeakHashMap<>();
                    private final WeakHashMap<WebView, String> reported = new WeakHashMap<>();
                    private final WeakHashMap<WebView, Integer> lastOffYs = new WeakHashMap<>();
                    private final WeakHashMap<WebView, FlatPanels> panels = new WeakHashMap<>();
                    private String script;
                    private final WeakHashMap<WebView, Boolean> rebound = new WeakHashMap<>();

                    private void pinHeader(WebView web, boolean enable) {
                        // TimeoutCheckWebView repositions itself with layout() during overscroll.
                        if (enable == rebound.containsKey(web)
                                || !"com.finshell.webview.web.TimeoutCheckWebView".equals(web.getClass().getName())) return;
                        try {
                            if (enable) {
                                java.lang.reflect.Field flag = web.getClass().getDeclaredField("needRebound");
                                flag.setAccessible(true);
                                rebound.put(web, flag.getBoolean(web));
                            }
                            web.getClass().getMethod("setNeedRebound", boolean.class)
                                    .invoke(web, !enable && rebound.get(web));
                            if (!enable) rebound.remove(web);
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                            rebound.remove(web);
                        }
                    }

                    private final WeakHashMap<WebView, Object> documents = new WeakHashMap<>();
                    private final WeakHashMap<WebView, State> applied = new WeakHashMap<>();
                    private final java.util.Set<java.lang.reflect.Method> callbacks = new java.util.HashSet<>();

                    private synchronized void watch(WebViewClient client) {
                        if (client == null) return;
                        for (String name : new String[]{"onPageCommitVisible", "onPageFinished"}) {
                            try {
                                java.lang.reflect.Method method = client.getClass().getMethod(name, WebView.class, String.class);
                                if (!callbacks.add(method)) continue;
                                GlassModule.addHook(new ArrayList<>(), method, new XC_MethodHook() {
                                    @Override
                                    protected void afterHookedMethod(MethodHookParam param) {
                                        if (!(param.args[0] instanceof WebView web) || pageHost(web) == null) return;
                                        if (param.args[1] != null && !param.args[1].equals(web.getUrl())) return;
                                        pinHeader(web, false);
                                        documents.remove(web);
                                        states.remove(web);
                                        panels.remove(web);
                                        applied.remove(web);
                                        reported.remove(web);
                                        if (web.isAttachedToWindow()) web.post(() -> apply(web, false));
                                    }
                                });
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                XposedBridge.log(error);
                            }
                        }
                    }

                    private void begin(WebView web, String page) {
                        Object token = new Object();
                        documents.put(web, token);
                        watch(web.getWebViewClient());
                        for (int delay : new int[]{250, 700, 1500}) {
                            web.postDelayed(() -> {
                                if (documents.get(web) != token || !web.isAttachedToWindow()
                                        || !page.equals(web.getUrl()) || pageHost(web) == null) return;
                                State state = states.get(web);
                                if (state == null || applied.get(web) != state || delay == 1500) apply(web, true);
                            }, delay);
                        }
                    }

                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        WebView web = (WebView) param.thisObject;
                        FlatPanels layout = panels.get(web);
                        if (layout == null || !web.isShown()) return;
                        LockWallpaper follow = wallpaper.get();
                        if (follow == null || !follow.supportsGlassSampling() || pageHost(web) == null) return;
                        int mode = follow.cardMode();
                        if (mode != SurfaceOptions.FLAT_GLASS && mode != SurfaceOptions.GLASS) return;
                        layout.draw((Canvas) param.args[0], web, follow, mode);
                        layout.measureIfDue(web, 450L);
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        apply((WebView) param.thisObject, false);
                    }

                    private void apply(WebView web, boolean retry) {
                        if (!web.isAttachedToWindow()) return;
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
                        if (page == null || before == null && !backgrounds.containsKey(web) && cards == SurfaceOptions.DEFAULT
                                && background == SurfaceOptions.DEFAULT) return;
                        boolean useNativeBackground = host != null && follow.hasCustomPageBackdrop();
                        if (host != null && (!documents.containsKey(web) || before != null && !page.equals(before.page()))) {
                            begin(web, page);
                        }
                        boolean supportsGlass = host != null && follow.supportsGlassSampling();
                        boolean nativePanels = supportsGlass
                                && (cards == SurfaceOptions.FLAT_GLASS || cards == SurfaceOptions.GLASS);
                        if (nativePanels) {
                            if (before != null && !page.equals(before.page())) panels.remove(web);
                            panels.computeIfAbsent(web, ignored -> new FlatPanels()).measure(web);
                            if (before != null && cards != before.cards()) {
                                web.postInvalidateOnAnimation();
                            }
                        } else {
                            panels.remove(web);
                        }
                        String wpUri = "";
                        int wpHash = 0;
                        int wpOffXInt = 0;
                        int wpOffYInt = 0;
                        int wpWInt = 0;
                        int wpHInt = 0;
                        SurfacePalette palette = follow.surfacePalette(ThemeBackgrounds.systemNight(web.getResources()));
                        String paletteJson = buildPaletteJson(palette);
                        int paletteHash = paletteJson.hashCode();
                        if (before != null && page.equals(before.page()) && cards == before.cards()
                                && supportsGlass == before.supportsGlass()
                                && useNativeBackground == before.nativeReady() && background == before.background() && accent == before.accent()
                                && paletteHash == before.paletteHash()
                                && glassBlur == before.glassBlur() && glassSpecular == before.glassSpecular()
                                && glassTint == before.glassTint() && glassGrain == before.glassGrain()
                                && transparency == before.transparency()
                                && wpHash == before.wpHash()
                                && wpOffXInt == before.wpOffX()
                                && wpWInt == before.wpW()
                                && wpHInt == before.wpH()) {
                            Integer prevY = lastOffYs.get(web);
                            if (prevY == null || prevY != wpOffYInt) {
                                lastOffYs.put(web, wpOffYInt);
                            }
                            if (!retry && now - before.at() < (applied.get(web) == before ? 1000 : 220)) return;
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

                        boolean detailWeb = ResourceIds.matchesId(host, CONTACTS, DETAIL_WEB_CONTAINER);
                        if (useNativeBackground && !detailWeb) {
                            Drawable original = host.getBackground();
                            Drawable wrapped = follow.wrap(original, false, () -> ThemeBackgrounds.systemNight(host.getResources()));
                            if (original != wrapped) host.setBackground(wrapped);
                        }
                        State request = new State(page, cards, background, accent, paletteHash, glassBlur, glassSpecular,
                                glassTint, glassGrain, transparency, wpHash, wpOffXInt, wpOffYInt, wpWInt, wpHInt,
                                useNativeBackground, supportsGlass, now);
                        states.put(web, request);
                        if (useNativeBackground && detailWeb) revealBackground(web);
                        int pageBackground = useNativeBackground ? background : SurfaceOptions.DEFAULT;
                        String command = script + "(" + cards + "," + pageBackground + "," + accent + ","
                                + glassBlur + "," + glassSpecular + "," + glassTint + "," + glassGrain + ","
                                + transparency + "," + org.json.JSONObject.quote(wpUri) + ","
                                + wpOffXInt + "," + wpOffYInt + ","
                                + wpWInt + "," + wpHInt + "," + detailWeb
                                + "," + paletteJson + "," + supportsGlass + ")";
                        web.post(() -> {
                            if (!web.isShown() || !web.isAttachedToWindow() || states.get(web) != request
                                    || !page.equals(web.getUrl()) || pageHost(web) != host) return;
                            if (!useNativeBackground) {
                                pinHeader(web, false);
                                restoreBackground(web);
                            }
                            web.evaluateJavascript(command, result -> {
                                if (!web.isShown() || !web.isAttachedToWindow() || states.get(web) != request
                                        || !page.equals(web.getUrl()) || pageHost(web) != host) return;
                                if (result == null || !result.startsWith("[")) {
                                    if (!"pending".equals(reported.put(web, "pending"))) {
                                        Log.i("NotificationGlass", "Business Hall document pending");
                                    }
                                    return;
                                }
                                try {
                                    JSONArray report = new JSONArray(result);
                                    int count = report.getInt(0);
                                    boolean ready = report.optBoolean(2);
                                    if (ready || background == SurfaceOptions.DEFAULT) applied.put(web, request);
                                    FlatPanels layout = panels.get(web);
                                    if (layout != null) layout.measure(web);
                                    boolean wallpaperReady = useNativeBackground && follow.pageWallpaperReady();
                                    pinHeader(web, wallpaperReady && ready && report.optBoolean(7));
                                    if (wallpaperReady && ready) {
                                        revealBackground(web);
                                    } else {
                                        restoreBackground(web);
                                    }
                                    String status = result + ":" + cards + ":" + wallpaperReady;
                                    if (!status.equals(reported.put(web, status))) {
                                        Log.i("NotificationGlass", "Business Hall cards=" + count
                                                + ", service row=" + report.getBoolean(1)
                                                + ", page=" + ready + ", fixed=" + report.optInt(3)
                                                + ", blocked=" + report.optInt(4) + ", captions=" + report.optInt(5)
                                                + ", pinned=" + report.optBoolean(7) + ", menus=" + report.optInt(6) + ", native wallpaper=" + wallpaperReady + ", style=" + cards);
                                    }
                                } catch (JSONException ignored) {
                                    // The document can change before the script runs.
                                }
                            });
                        });
                    }

                    private void revealBackground(WebView web) {
                        if (backgrounds.containsKey(web)) return;
                        Drawable original = web.getBackground();
                        backgrounds.put(web, original instanceof android.graphics.drawable.ColorDrawable color
                                ? new android.graphics.drawable.ColorDrawable(color.getColor()) : original);
                        web.setBackgroundColor(Color.TRANSPARENT);
                    }

                    private void restoreBackground(WebView web) {
                        if (!backgrounds.containsKey(web)) return;
                        Drawable original = backgrounds.remove(web);

                        web.setBackgroundColor(original instanceof android.graphics.drawable.ColorDrawable color
                                ? color.getColor() : Color.WHITE);
                        web.setBackground(original);
                    }
        }
        HallHook hook = new HallHook();
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(WebView.class, "onDraw", Canvas.class), hook);
        GlassModule.addHook(new ArrayList<>(), GlassModule.exact(WebView.class, "setWebViewClient", WebViewClient.class),
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args[0] instanceof WebViewClient client) hook.watch(client);
                    }
                });
        installNativeSimPillHooks(wallpaper);
    }

    // Keep card positions in document coordinates so ordinary WebView scrolls need no JS round trip.
    static final class FlatPanels {
        private final String query;

        FlatPanels() {
            this("window.__notificationGlassBusinessHall?.geometry?.()");
        }

        FlatPanels(String query) {
            this.query = query;
        }
        private record Card(Rect bounds, Path shape, float radius) {}
        private final ArrayList<Card> cards = new ArrayList<>();
        private final ArrayList<LiquidGlass.Slot> liquidSlots = new ArrayList<>();
        private final Path mask = new Path();
        private final Rect area = new Rect();
        private final Rect drawBounds = new Rect();
        private final float[] corners = new float[4];
        private boolean pending;
        private String last;
        private int width;
        private long lastMeasuredAt;

        void measureIfDue(WebView web, long intervalMs) {
            long now = SystemClock.uptimeMillis();
            if (pending || (!cards.isEmpty() && width == web.getWidth() && now - lastMeasuredAt < intervalMs)) {
                return;
            }
            measure(web);
        }

        void measure(WebView web) {
            if (pending) return;
            pending = true;
            lastMeasuredAt = SystemClock.uptimeMillis();
            web.post(() -> {
                if (!web.isAttachedToWindow() || !web.isShown()) {
                    pending = false;
                    return;
                }
                web.evaluateJavascript(query, value -> {
                    pending = false;
                    if (value == null || !value.startsWith("[") || value.length() > 8192
                            || (value.equals(last) && width == web.getWidth())) return;
                    try {
                        JSONArray result = new JSONArray(value);
                        JSONArray rows = result.getJSONArray(1);
                        int cssWidth = result.getInt(0);
                        if (cssWidth <= 0 || rows.length() > 64 || web.getWidth() <= 0) return;
                        float scale = (float) web.getWidth() / cssWidth;
                        ArrayList<Card> next = new ArrayList<>();
                        for (int i = 0; i < rows.length(); i++) {
                            JSONArray r = rows.getJSONArray(i);
                            Rect box = new Rect(Math.round(r.getInt(0) * scale), Math.round(r.getInt(1) * scale),
                                    Math.round(r.getInt(2) * scale), Math.round(r.getInt(3) * scale));
                            if (box.isEmpty()) continue;
                            float radius = Math.min(r.getInt(4) * scale,
                                    Math.min(box.width(), box.height()) * 0.5f);
                            Path shape = new Path();
                            shape.addRoundRect(box.left, box.top, box.right, box.bottom, radius, radius, Path.Direction.CW);
                            next.add(new Card(box, shape, radius));
                        }
                        cards.clear();
                        cards.addAll(next);
                        width = web.getWidth();
                        last = value;
                        web.postInvalidateOnAnimation();
                    } catch (JSONException ignored) {
                        // Navigation can replace the document while the query is pending.
                    }
                });
            });
        }

        void draw(Canvas canvas, WebView web, LockWallpaper follow) {
            draw(canvas, web, follow, follow.cardMode());
        }

        void draw(Canvas canvas, WebView web, LockWallpaper follow, int mode) {
            if (cards.isEmpty() || width != web.getWidth()) return;
            int x = web.getScrollX(), y = web.getScrollY();
            area.set(x, y, x + width, y + web.getHeight());
            boolean dim = follow.isWindowDimmed(web);
            if (mode == SurfaceOptions.GLASS) {
                int backdropAlpha = follow.shadeGlassOpacity(255);
                int maxCardHeight = Math.max(web.getHeight() * 2, 4096);
                int ext = Math.round(28f * web.getResources().getDisplayMetrics().density);
                int slotIndex = 0;
                for (Card card : cards) {
                    Rect cb = card.bounds();
                    if (!Rect.intersects(area, cb)) continue;
                    LiquidGlass.Slot slot;
                    if (slotIndex < liquidSlots.size()) {
                        slot = liquidSlots.get(slotIndex);
                    } else {
                        slot = new LiquidGlass.Slot();
                        liquidSlots.add(slot);
                    }
                    slotIndex++;
                    Rect target;
                    if (cb.height() <= maxCardHeight) {
                        target = cb;
                        LiquidGlass.setUniformRadius(corners, card.radius());
                    } else {
                        int top = Math.max(cb.top, area.top - ext);
                        int bottom = Math.min(cb.bottom, area.bottom + ext);
                        if (bottom <= top) continue;
                        drawBounds.set(cb.left, top, cb.right, bottom);
                        float topR = top == cb.top ? card.radius() : 0f;
                        float bottomR = bottom == cb.bottom ? card.radius() : 0f;
                        corners[0] = topR;
                        corners[1] = topR;
                        corners[2] = bottomR;
                        corners[3] = bottomR;
                        target = drawBounds;
                    }
                    boolean refracted = backdropAlpha > 0
                            && LiquidGlass.drawRefractedBackdrop(slot, canvas, web, target, corners,
                                    card.shape(), 9f, 20f, 22f, .34f, backdropAlpha,
                                    (c, padded) -> follow.drawPageLensBackdrop(c, padded, web, dim, 255, true));
                    if (!refracted && backdropAlpha > 0) {
                        int save = canvas.save();
                        try {
                            canvas.clipPath(card.shape());
                            follow.drawPageLensBackdrop(canvas, target, web, dim, backdropAlpha, true);
                        } finally {
                            canvas.restoreToCount(save);
                        }
                    }
                    LiquidGlass.drawSpecularOverlay(slot, canvas, web, target, corners,
                            card.shape(), true, !refracted && backdropAlpha > 0, 255, 0x46101826);
                }
                return;
            }
            mask.rewind();
            for (Card card : cards) {
                if (Rect.intersects(area, card.bounds())) mask.addPath(card.shape());
            }
            if (mask.isEmpty()) return;
            LiquidGlass.drawFlatGlassBackdrop(canvas, web, area, mask, 255,
                    (c, bounds) -> follow.drawPageLensBackdrop(c, bounds, web, dim, 255, true));
            for (Card card : cards) {
                if (Rect.intersects(area, card.bounds())) {
                    LiquidGlass.drawFlatGlassOverlay(canvas, web, card.bounds(), card.shape(), 255, false);
                }
            }
        }
    }

    private static final long SIM_PILL_NEGATIVE_TTL_MS = 1000L;
    private static final int MAX_ENTRY_NAME_CACHE = 256;
    private static final WeakHashMap<Resources, HashMap<Integer, String>> ENTRY_NAME_CACHE = new WeakHashMap<>();

    private record NegativeEntry(int id, int textKey, long expiresAt) {}

    private static void installNativeSimPillHooks(Supplier<LockWallpaper> wallpaper) {
        try {
            XC_MethodHook tintBluePill = new XC_MethodHook() {
                private final WeakHashMap<View, NegativeEntry> negativeCache = new WeakHashMap<>();
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    View view = (View) param.thisObject;
                    if (view == null || view instanceof WebView || view.getWidth() <= 0 || view.getHeight() <= 0) {
                        return;
                    }
                    LockWallpaper follow = wallpaper.get();
                    int accent = ThemeColors.accent(follow);
                    if (accent < 0 || !isBusinessHallSimPillCached(view, negativeCache)) {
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

    private static boolean isBusinessHallSimPillCached(View view, WeakHashMap<View, NegativeEntry> negativeCache) {
        int id = view.getId();
        int textKey = view instanceof TextView tv ? carrierTextKey(tv.getText()) : 0;
        long now = SystemClock.uptimeMillis();
        synchronized (negativeCache) {
            NegativeEntry cached = negativeCache.get(view);
            if (cached != null && cached.id == id && cached.textKey == textKey && now < cached.expiresAt) {
                return false;
            }
        }
        if (isBusinessHallSimPill(view)) {
            synchronized (negativeCache) {
                negativeCache.remove(view);
            }
            return true;
        }
        synchronized (negativeCache) {
            negativeCache.put(view, new NegativeEntry(id, textKey, now + SIM_PILL_NEGATIVE_TTL_MS));
        }
        return false;
    }

    private static int carrierTextKey(CharSequence cs) {
        if (cs == null || cs.length() < 2 || cs.length() > 14) {
            return 0;
        }
        return cs.toString().hashCode();
    }

    private static boolean looksLikeCarrierText(CharSequence cs) {
        if (cs == null || cs.length() < 2 || cs.length() > 14) {
            return false;
        }
        String text = cs.toString().replace(" ", "");
        return text.startsWith("中国电信") || text.startsWith("中国移动")
                || text.startsWith("中国联通") || text.startsWith("中国广电")
                || text.startsWith("电信") || text.startsWith("移动")
                || text.startsWith("联通") || text.startsWith("广电");
    }

    private static String cachedEntryName(View view) {
        int id = view.getId();
        if (id == View.NO_ID) {
            return "";
        }
        Resources resources = view.getResources();
        if (resources == null) {
            return "";
        }
        synchronized (ENTRY_NAME_CACHE) {
            HashMap<Integer, String> byId = ENTRY_NAME_CACHE.get(resources);
            if (byId != null) {
                String cached = byId.get(id);
                if (cached != null) {
                    return cached;
                }
            }
        }
        String name = entryName(view);
        synchronized (ENTRY_NAME_CACHE) {
            HashMap<Integer, String> byId = ENTRY_NAME_CACHE.computeIfAbsent(resources, ignored -> new HashMap<>());
            if (byId.size() >= MAX_ENTRY_NAME_CACHE) {
                byId.clear();
            }
            byId.put(id, name);
        }
        return name;
    }

    private static boolean isBusinessHallSimPill(View view) {
        if (view == null || view instanceof WebView) {
            return false;
        }
        if (ResourceIds.matchesId(view, CONTACTS, BUSINESS_SIM_INFO)
                || BUSINESS_SIM_INFO.equals(cachedEntryName(view))) {
            return true;
        }
        if (isInsideSimInfo(view)) {
            return true;
        }
        if (view instanceof TextView tv && looksLikeCarrierText(tv.getText()) && isInBusinessHall(view)) {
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
            if (ResourceIds.matchesId(p, CONTACTS, BUSINESS_SIM_INFO)
                    || BUSINESS_SIM_INFO.equals(cachedEntryName(p))) {
                return true;
            }
            if (ResourceIds.matchesId(p, CONTACTS, ROOT_VIEW)) {
                return false;
            }
        }
        return false;
    }

    private static boolean isInBusinessHall(View view) {
        for (ViewParent parent = view.getParent(); parent instanceof View p; parent = p.getParent()) {
            if (ResourceIds.matchesId(p, CONTACTS, MAIN_WEB_CONTAINER)
                    || ResourceIds.matchesId(p, CONTACTS, BUSINESS_HALL_SHELL)
                    || ResourceIds.matchesId(p, CONTACTS, BUSINESS_SIM_INFO)) {
                return true;
            }
            String entry = cachedEntryName(p);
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
        if (!ResourceIds.matchesId(bar, CONTACTS, APP_BAR) || !(pageHost(bar) instanceof ViewGroup host)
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
        return wallpaper.drawInWindow(canvas, bar, wallpaper.isWindowDimmed(bar));
    }

    private static View pageHost(View child) {
        View hall = null;
        View coordinator = null;
        for (ViewParent parent = child.getParent(); parent instanceof View view; parent = view.getParent()) {
            if (ResourceIds.matchesId(view, CONTACTS, DETAIL_WEB_CONTAINER)
                    && child instanceof WebView && AppThemeBackgrounds.isBusinessWebPage(child)) {
                return view;
            }
            if (hall == null && (ResourceIds.matchesId(view, CONTACTS, MAIN_WEB_CONTAINER)
                    || ResourceIds.matchesId(view, CONTACTS, BUSINESS_HALL_SHELL))) {
                hall = view;
            }
            if (coordinator == null && "CoordinatorLayout".equals(view.getClass().getSimpleName())
                    && ResourceIds.matchesId(view, CONTACTS, ROOT_VIEW)) {
                coordinator = view;
            }
            if (hall != null && coordinator != null) return coordinator;
        }
        // Older web-only halls have neither a native header nor a blur overlay.
        return hall != null && child instanceof WebView
                && ResourceIds.resolve(hall.getResources(), CONTACTS, "id", ROOT_VIEW) == 0 ? hall : null;
    }

    private static String buildPaletteJson(SurfacePalette palette) {
        return "{\"outer\":\"" + rgbTriplet(palette.cardComposite())
                + "\",\"page\":\"" + rgbTriplet(palette.pageBg())
                + "\",\"inner\":\"" + rgbTriplet(palette.subCardComposite())
                + "\",\"pillActive\":\"" + rgbTriplet(palette.cardComposite())
                + "\",\"border\":\"" + cssRgba(palette.cardBorder())
                + "\",\"textPrimary\":\"" + cssRgba(palette.textPrimary())
                + "\",\"textSecondary\":\"" + cssRgba(palette.textSecondary())
                + "\",\"textAccent\":\"" + cssRgba(palette.textAccent())
                + "\",\"iconPrimary\":\"" + cssRgba(palette.iconPrimary())
                + "\"}";
    }

    private static String rgbTriplet(int color) {
        return ((color >>> 16) & 0xff) + "," + ((color >>> 8) & 0xff) + "," + (color & 0xff);
    }

    private static String cssRgba(int color) {
        int a = (color >>> 24) & 0xff;
        return String.format(Locale.US, "rgba(%d,%d,%d,%.2f)",
                (color >>> 16) & 0xff, (color >>> 8) & 0xff, color & 0xff, a / 255.0);
    }

    private record State(String page, int cards, int background, int accent, int paletteHash,
            int glassBlur, int glassSpecular, int glassTint, int glassGrain, int transparency,
            int wpHash, int wpOffX, int wpOffY, int wpW, int wpH, boolean nativeReady,
            boolean supportsGlass, long at) {}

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
            overlay = ResourceIds.findByName(host, CONTACTS, APP_BAR_BLUR);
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
