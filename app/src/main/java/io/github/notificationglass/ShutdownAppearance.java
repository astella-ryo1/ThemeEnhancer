package io.github.notificationglass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.os.Handler;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;

final class ShutdownAppearance {
    private final HardwareBackdrop liveBlur = new HardwareBackdrop();
    private final HardwareBackdrop backdropBlur = new HardwareBackdrop();
    private static final String SHUTDOWN = "com.oplus.systemui.shutdown.";

    private final BooleanSupplier enabled;
    private final IntSupplier sliderStyle;
    private final Supplier<LockWallpaper> wallpaper;
    private final WeakHashMap<View, Boolean> views = new WeakHashMap<>();
    private final float[] glassCorners = new float[4];
    private final WeakHashMap<ShutdownBackdropDrawable, Boolean> backdrops = new WeakHashMap<>();
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path barPath = new Path();
    private final Rect barBounds = new Rect();
    private final RectF barBorder = new RectF();

    ShutdownAppearance(BooleanSupplier enabled, IntSupplier sliderStyle, Supplier<LockWallpaper> wallpaper) {
        this.enabled = enabled;
        this.sliderStyle = sliderStyle;
        this.wallpaper = wallpaper;
    }

    void install(ClassLoader loader, List<XC_MethodHook.Unhook> hooks) throws ReflectiveOperationException {
        Class<?> manager = GlassModule.load(loader, SHUTDOWN + "ShutdownBlurManager");
        Class<?> shutdownView = GlassModule.load(loader, SHUTDOWN + "OplusShutdownView");
        Field nativeBarPaint = GlassModule.field(shutdownView, "mBarPaint");
        Field nativeBarRect = GlassModule.field(shutdownView, "mBarRectF");
        Field nativeBarAlpha = GlassModule.field(shutdownView, "mBarAlpha");
        Field nativeHandlerAlpha = GlassModule.field(shutdownView, "mHandlerAlpha");
        Field nativeBarMaskPaint = GlassModule.field(shutdownView, "mBarMaskPaint");
        Field nativeHandlerTransition = GlassModule.field(shutdownView, "mHandlerTransition");
        Field nativeIsPortrait = GlassModule.field(shutdownView, "mIsPortrait");
        Field nativeBarRadius = GlassModule.field(shutdownView, "mBarRadius");
        Method onDraw = GlassModule.exact(shutdownView, "onDraw", Canvas.class);
        GlassModule.addHook(hooks, GlassModule.exact(manager, "getShutdownBackground",
                Context.class, View.class, Handler.class), new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!param.hasThrowable() && param.getResult() instanceof Drawable original
                        && !(original instanceof ShutdownBackdropDrawable)) {
                    param.setResult(wrap(original, (View) param.args[1]));
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(shutdownView, "setActionsBackgroundDrawable",
                Drawable.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                views.putIfAbsent(view, null);
                if (param.args[0] instanceof Drawable original) {
                    param.args[0] = wrap(original, view);
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(shutdownView, "drawSmoothRoundRect",
                Canvas.class, RectF.class, int.class, Paint.class), new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                if (param.args[1] != nativeBarRect.get(view)) {
                    return;
                }
                boolean mask = param.args[3] == nativeBarMaskPaint.get(view);
                if (!mask && param.args[3] != nativeBarPaint.get(view)) {
                    return;
                }
                views.putIfAbsent(view, null);
                int style = activeStyle();
                if (style != ThemePreferences.POWER_SLIDER_GLASS
                        && style != ThemePreferences.POWER_SLIDER_FLAT_GLASS) liveBlur.removeBlur(view);
                if (style == ThemePreferences.POWER_SLIDER_DEFAULT) {
                    return;
                }
                param.setResult(null);
                int alpha = fullAlpha(nativeBarAlpha.getFloat(view));
                Canvas canvas = (Canvas) param.args[0];
                RectF rect = (RectF) param.args[1];
                if (!mask && (alpha <= 0 || rect.isEmpty())) liveBlur.removeBlur(view);
                if (alpha > 0 && !rect.isEmpty()) {
                    int radius = (Integer) param.args[2];
                    if (mask) {
                        drawDragGlow(canvas, rect, radius, alpha, nativeHandlerTransition.getFloat(view),
                                nativeHandlerAlpha.getFloat(view), style, true);
                    } else {
                        drawBar(canvas, rect, radius, alpha, view, wallpaper.get(), style);
                    }
                }
            }
        });
        // Landscape draws its mask directly on the canvas.
        ThreadLocal<View> landscapeView = new ThreadLocal<>();
        GlassModule.addHook(hooks, onDraw, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                View view = (View) param.thisObject;
                if (!nativeIsPortrait.getBoolean(view) && activeStyle() != ThemePreferences.POWER_SLIDER_DEFAULT) {
                    param.setObjectExtra("shutdownLandscape", view);
                    param.setObjectExtra("shutdownPreviousView", landscapeView.get());
                    landscapeView.set(view);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.getObjectExtra("shutdownLandscape") != null) {
                    if (param.getObjectExtra("shutdownPreviousView") instanceof View previous) {
                        landscapeView.set(previous);
                    } else {
                        landscapeView.remove();
                    }
                }
            }
        });
        GlassModule.addHook(hooks, GlassModule.exact(Canvas.class, "drawRect", RectF.class, Paint.class),
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                        View view = landscapeView.get();
                        if (view == null || param.args[1] != nativeBarMaskPaint.get(view)) {
                            return;
                        }
                        int style = activeStyle();
                        if (style != ThemePreferences.POWER_SLIDER_DEFAULT) {
                            param.setResult(null);
                            drawDragGlow((Canvas) param.thisObject, (RectF) nativeBarRect.get(view),
                                    nativeBarRadius.getInt(view), fullAlpha(nativeBarAlpha.getFloat(view)),
                                    nativeHandlerTransition.getFloat(view), nativeHandlerAlpha.getFloat(view),
                                    style, false);
                        }
                    }
                });
        GlassModule.deoptimizeIfAvailable(onDraw);
    }

    private int activeStyle() {
        return enabled.getAsBoolean() ? sliderStyle.getAsInt() : ThemePreferences.POWER_SLIDER_DEFAULT;
    }

    private static int fullAlpha(float barAlpha) {
        float fade = barAlpha <= 0f ? 0f : Math.min(1f, barAlpha / .2f);
        return Math.max(0, Math.min(255, Math.round(255f * fade)));
    }

    private Drawable wrap(Drawable original, View host) {
        LockWallpaper follow = wallpaper.get();
        if (follow != null && host != null) {
            follow.observeView(host);
        }
        if (original instanceof ShutdownBackdropDrawable backdrop) {
            if (backdrop.host.get() == null && host != null) {
                backdrop.host = new WeakReference<>(host);
            }
            return backdrop;
        }
        Drawable.Callback callback = original.getCallback();
        Rect bounds = new Rect(original.getBounds());
        int[] state = original.getState();
        int level = original.getLevel();
        int layoutDirection = original.getLayoutDirection();
        boolean visible = original.isVisible();
        ShutdownBackdropDrawable backdrop = new ShutdownBackdropDrawable(original, host);
        backdrop.setBounds(bounds);
        backdrop.setState(state);
        backdrop.setLevel(level);
        backdrop.setLayoutDirection(layoutDirection);
        backdrop.setVisible(visible, false);
        backdrop.setCallback(callback);
        backdrops.put(backdrop, true);
        return follow != null ? follow.track(backdrop) : backdrop;
    }

    private void drawBar(Canvas canvas, RectF rect, int radius, int alpha, View view, LockWallpaper follow,
            int style) {
        int color = follow == null ? RenderOptions.DEFAULT_COLOR : follow.surfaceColor();
        float corner = shapeBar(rect, radius);
        if (style == ThemePreferences.POWER_SLIDER_COLOR) {
            MaterialParams mp = MaterialParams.current();
            barPaint.setStyle(Paint.Style.FILL);
            int solid = darken(color, .72f);
            int baseSolid = Color.luminance(solid) > .18f ? darken(solid, .65f) : solid;
            int adjustedSolid = mp.applySolidArgb(baseSolid, 0xf2);
            barPaint.setColor(adjustedSolid);
            barPaint.setAlpha(((adjustedSolid >>> 24) & 0xff) * alpha / 255);
            canvas.drawPath(barPath, barPaint);
            int borderAlpha = mp.scaleBorderAlpha(0x55);
            if (borderAlpha > 0) {
                barPaint.setStyle(Paint.Style.STROKE);
                float stroke = 1.5f * view.getResources().getDisplayMetrics().density;
                barPaint.setStrokeWidth(stroke);
                barPaint.setColor(0x00ffffff | (borderAlpha << 24));
                barPaint.setAlpha(borderAlpha * alpha / 255);
                barBorder.set(rect);
                barBorder.inset(stroke / 2f, stroke / 2f);
                float innerCorner = Math.max(0f, corner - stroke / 2f);
                canvas.drawRoundRect(barBorder, innerCorner, innerCorner, barPaint);
            }
        } else if (style == ThemePreferences.POWER_SLIDER_FLAT_GLASS) {
            rect.roundOut(barBounds);
            LiquidGlass.setUniformRadius(glassCorners, corner);
            boolean night = ThemeBackgrounds.systemNight(view.getResources());
            boolean hasBackdrop = follow != null && follow.enabled()
                    && follow.params().transparency() < 100;
            if (!hasBackdrop && MaterialParams.current().glassBlur() > 0) {
                liveBlur.drawHardwareBlur(view, canvas, barBounds, corner, 14, night, alpha);
            } else {
                liveBlur.removeBlur(view);
                if (hasBackdrop) {
                    LiquidGlass.drawFlatGlassBackdrop(canvas, view, barBounds, glassCorners, barPath,
                            follow.shadeGlassOpacity(alpha),
                            (recording, padded) -> follow.drawPageLensBackdrop(recording, padded,
                                    view, night, 255, true));
                }
            }
            LiquidGlass.drawFlatGlassOverlay(canvas, view, barBounds, glassCorners, barPath, alpha, false);
        } else {
            rect.roundOut(barBounds);
            LiquidGlass.setUniformRadius(glassCorners, corner);
            boolean night = ThemeBackgrounds.systemNight(view.getResources());
            boolean hasBackdrop = follow != null && follow.enabled()
                    && follow.params().transparency() < 100;
            boolean hardware = false;
            boolean refracted = false;
            if (!hasBackdrop) {
                hardware = liveBlur.drawHardwareBlur(view, canvas, barBounds, corner, 14, night, alpha);
            } else {
                liveBlur.removeBlur(view);
            }
            if (!hardware && follow != null && follow.enabled()) {
                refracted = LiquidGlass.drawRefractedBackdrop(canvas, view, barBounds, glassCorners,
                        barPath, 3.5f, 24f, 26f, .42f, follow.shadeGlassOpacity(alpha),
                        (recording, padded) -> follow.drawPageLensBackdrop(recording, padded, view, night, 255, true));
            }
            LiquidGlass.drawSpecularOverlay(canvas, view, barBounds, glassCorners, barPath,
                    true, !(hardware || refracted), alpha, 0x3c0e1626);
        }
    }

    private float shapeBar(RectF rect, int radius) {
        float corner = Math.max(0f, Math.min(radius, Math.min(rect.width(), rect.height()) * .5f));
        barPath.rewind();
        barPath.addRoundRect(rect, corner, corner, Path.Direction.CW);
        return corner;
    }

    private void drawDragGlow(Canvas canvas, RectF rect, int radius, int alpha, float transition,
            float handlerAlpha, int style, boolean portrait) {
        float amount = Math.min(1f, Math.abs(transition));
        if (!(amount > .001f) || !(handlerAlpha > 0f) || alpha == 0 || rect.isEmpty()) {
            return;
        }
        boolean reboot = transition < 0f;
        float x = portrait ? rect.centerX() : reboot ? rect.left : rect.right;
        float y = portrait ? reboot ? rect.top : rect.bottom : rect.centerY();
        float span = (reboot ? 1f : -1f) * amount;
        int glow = 0x99ffffff;
        if (style == ThemePreferences.POWER_SLIDER_COLOR) {
            LockWallpaper follow = wallpaper.get();
            int color = follow == null ? RenderOptions.DEFAULT_COLOR : follow.surfaceColor();
            int r = Math.round(Color.red(color) * .55f + 115f);
            int g = Math.round(Color.green(color) * .55f + 115f);
            int b = Math.round(Color.blue(color) * .55f + 115f);
            glow = Color.argb(0xaa, r, g, b);
        }
        shapeBar(rect, radius);
        try {
            barPaint.setStyle(Paint.Style.FILL);
            barPaint.setColor(Color.WHITE);
            barPaint.setAlpha(alpha);
            barPaint.setShader(new LinearGradient(x, y,
                    portrait ? x : x + span * rect.width(), portrait ? y + span * rect.height() : y,
                    glow, glow & 0x00ffffff, Shader.TileMode.CLAMP));
            canvas.drawPath(barPath, barPaint);
        } finally {
            barPaint.setShader(null);
        }
    }

    private static int darken(int color, float strength) {
        return Color.rgb(Math.round(Color.red(color) * strength), Math.round(Color.green(color) * strength),
                Math.round(Color.blue(color) * strength));
    }

    void refresh() {
        int style = activeStyle();
        if (style != ThemePreferences.POWER_SLIDER_GLASS
                && style != ThemePreferences.POWER_SLIDER_FLAT_GLASS) liveBlur.clear();
        LockWallpaper follow = wallpaper.get();
        if (!enabled.getAsBoolean() || follow == null || !follow.enabled()
                || follow.params().transparency() <= 0 || follow.params().backdropBlur() <= 0) {
            backdropBlur.clear();
        }
        List.copyOf(views.keySet()).forEach(View::invalidate);
        List.copyOf(backdrops.keySet()).forEach(Drawable::invalidateSelf);
    }

    private final class ShutdownBackdropDrawable extends DrawableWrapper {
        private WeakReference<View> host;
        private int alpha;

        ShutdownBackdropDrawable(Drawable original, View view) {
            super(original);
            host = new WeakReference<>(view);
            alpha = original.getAlpha();
        }

        @Override
        public void draw(Canvas canvas) {
            LockWallpaper follow = wallpaper.get();
            View view = host.get();
            if (view == null && getCallback() instanceof View callbackView) {
                view = callbackView;
            }
            if (enabled.getAsBoolean() && follow != null && follow.pageWallpaperReady() && view != null) {
                follow.observeView(view);
                Rect bounds = getBounds();
                if (alpha <= 0 || bounds.isEmpty()) {
                    backdropBlur.removeBlur(view);
                    return;
                }
                SurfaceOptions.BackgroundParams params = follow.params();
                int transparency = params.transparency();
                int blurPct = params.backdropBlur();
                if (transparency > 0 && blurPct > 0) {
                    backdropBlur.drawBackdropBlur(view, canvas, bounds, blurPct, alpha);
                } else {
                    backdropBlur.removeBlur(view);
                }
                if (follow.drawPageBackdrop(canvas, bounds, view,
                        ThemeBackgrounds.systemNight(view.getResources()), alpha, null)) {
                    return;
                }
                backdropBlur.removeBlur(view);
            } else if (view != null) {
                backdropBlur.removeBlur(view);
            }
            super.draw(canvas);
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
            if (alpha <= 0) {
                View view = host.get();
                if (view == null && getCallback() instanceof View callbackView) {
                    view = callbackView;
                }
                if (view != null) {
                    backdropBlur.removeBlur(view);
                }
            }
            super.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public int getAlpha() { return alpha; }
        @Override public ConstantState getConstantState() { return null; }
    }
}
