package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import java.util.ArrayList;
import java.util.WeakHashMap;

final class BannerLiquidRim {
    private static final float BASE_BLUR_DP = 2.5f;
    private static final float BASE_REFRACTION_HEIGHT_DP = 22f;
    private static final float BASE_REFRACTION_AMOUNT_DP = 26f;
    private static final float BASE_CHROMATIC_ABERRATION = 0.50f;
    private static final float FEATHER_START = 0.42f;

    // Rounded-rectangle SDF outer-rim refraction + 7-channel chromatic dispersion.
    // Keeps the interior (-sd >= refractionHeight) completely transparent so the
    // VSync-synchronous SurfaceFlinger HardwareBackdrop shows through at 0-frame lag.
    private static final String RIM_LENS = """
            uniform shader content;
            uniform float2 size;
            uniform float2 offset;
            uniform float4 cornerRadii;
            uniform float refractionHeight;
            uniform float refractionAmount;
            uniform float depthEffect;
            uniform float chromaticAberration;
            uniform float featherStart;
            uniform float rimOpacity;

            float radiusAt(float2 coord, float4 radii) {
                if (coord.x >= 0.0) {
                    return coord.y <= 0.0 ? radii.y : radii.z;
                }
                return coord.y <= 0.0 ? radii.x : radii.w;
            }

            float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
                float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
                float outside = length(max(cornerCoord, 0.0)) - radius;
                float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
                return outside + inside;
            }

            float2 safeNormalize(float2 v) {
                return v / max(length(v), 0.0001);
            }

            float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
                float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
                if (cornerCoord.x > 0.0 || cornerCoord.y > 0.0) {
                    return sign(coord) * safeNormalize(max(cornerCoord, 0.0));
                }
                float gradX = step(cornerCoord.y, cornerCoord.x);
                return sign(coord) * float2(gradX, 1.0 - gradX);
            }

            float circleMap(float x) {
                return 1.0 - sqrt(max(0.0, 1.0 - x * x));
            }

            half4 main(float2 coord) {
                float2 halfSize = size * 0.5;
                float2 centeredCoord = (coord + offset) - halfSize;
                float radius = radiusAt(centeredCoord, cornerRadii);
                float sd = sdRoundedRect(centeredCoord, halfSize, radius);
                if (sd >= 0.5 || -sd >= refractionHeight) {
                    return half4(0.0);
                }
                float edgeAA = smoothstep(0.5, -0.75, sd);
                sd = min(sd, 0.0);

                float t = clamp(-sd / max(refractionHeight, 0.0001), 0.0, 1.0);
                float rimMask = (1.0 - smoothstep(featherStart, 1.0, t)) * rimOpacity * edgeAA;
                if (rimMask <= 0.001) {
                    return half4(0.0);
                }

                float d = circleMap(1.0 - t) * refractionAmount;
                float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
                float2 grad = safeNormalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius)
                        + depthEffect * safeNormalize(centeredCoord + float2(0.0001)));

                float2 refractedCoord = coord + d * grad;
                float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y)
                        / max(halfSize.x * halfSize.y, 1.0));
                float2 dispersedCoord = d * grad * dispersionIntensity;

                half4 color = half4(0.0);
                half4 red = content.eval(refractedCoord + dispersedCoord);
                color.r += red.r / 3.5;
                color.a += red.a / 7.0;

                half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
                color.r += orange.r / 3.5;
                color.g += orange.g / 7.0;
                color.a += orange.a / 7.0;

                half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
                color.r += yellow.r / 3.5;
                color.g += yellow.g / 3.5;
                color.a += yellow.a / 7.0;

                half4 green = content.eval(refractedCoord);
                color.g += green.g / 3.5;
                color.a += green.a / 7.0;

                half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
                color.g += cyan.g / 3.5;
                color.b += cyan.b / 3.0;
                color.a += cyan.a / 7.0;

                half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
                color.b += blue.b / 3.0;
                color.a += blue.a / 7.0;

                half4 purple = content.eval(refractedCoord - dispersedCoord);
                color.r += purple.r / 7.0;
                color.b += purple.b / 3.0;
                color.a += purple.a / 7.0;

                return color * half(rimMask);
            }
            """;

    // Drawing hooks run on the UI thread. RimState holds no strong reference to its host View.
    private final WeakHashMap<View, RimState> states = new WeakHashMap<>();
    private final View.OnAttachStateChangeListener lifecycle = new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow(View v) {
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            release(v);
        }
    };

    boolean drawRim(Canvas canvas, View host, Rect bounds, float[] corners, Path clipPath,
            int alpha, LiveScreenBackdrop liveScreen) {
        if (host == null || liveScreen == null || bounds.isEmpty() || alpha <= 0
                || !supportsShaders(canvas) || !host.isAttachedToWindow() || !host.isShown()
                || host.getWindowVisibility() != View.VISIBLE) {
            if (host != null) {
                release(host);
                if (liveScreen != null) {
                    liveScreen.releaseTarget(host);
                }
            }
            return false;
        }
        MaterialParams mp = MaterialParams.current();
        float refractionScale = mp.glassRefraction() / 100f;
        if (refractionScale <= 0.001f) {
            release(host);
            liveScreen.releaseTarget(host);
            return false;
        }
        float blurScale = mp.glassBlur() / 100f;
        float dispersionScale = mp.glassDispersion() / 100f;
        float density = host.getResources().getDisplayMetrics().density;
        int w = bounds.width();
        int h = bounds.height();
        float shortSide = Math.min(w, h);
        float blurPx = BASE_BLUR_DP * blurScale * density;
        float heightPx = Math.min(BASE_REFRACTION_HEIGHT_DP * refractionScale * density, shortSide * 0.38f);
        float amountPx = Math.min(BASE_REFRACTION_AMOUNT_DP * refractionScale * density, shortSide * 0.42f);
        if (heightPx < 1.5f || amountPx < 0.5f) {
            release(host);
            liveScreen.releaseTarget(host);
            return false;
        }
        if (!liveScreen.hasReadyFrame(host)) {
            liveScreen.ensureTracking(host);
            return false;
        }
        float effectiveDispersion = BASE_CHROMATIC_ABERRATION * dispersionScale;
        int pad = (int) Math.ceil(amountPx * (1f + effectiveDispersion) + blurPx + 2f);
        float limit = shortSide * 0.5f;
        RimGeometry geometry = new RimGeometry(w, h, pad,
                Math.min(corners[0], limit), Math.min(corners[1], limit),
                Math.min(corners[2], limit), Math.min(corners[3], limit),
                heightPx, amountPx, effectiveDispersion, blurPx, FEATHER_START, 1f);

        RimState state = states.get(host);
        if (state == null) {
            state = new RimState();
            states.put(host, state);
            host.addOnAttachStateChangeListener(lifecycle);
            state.attachRegistered = true;
        } else if (!state.attachRegistered) {
            host.addOnAttachStateChangeListener(lifecycle);
            state.attachRegistered = true;
        }
        if (state.unavailable) {
            return false;
        }
        try {
            if (state.node == null) {
                state.node = new RenderNode("Banner liquid glass rim");
                state.rimLens = new RuntimeShader(RIM_LENS);
                ColorMatrix saturation = new ColorMatrix();
                saturation.setSaturation(1.5f);
                state.vibrancy = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(saturation));
            }
            if (!geometry.equals(state.geometry)) {
                updateRim(state, geometry);
            }
        } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
            state.unavailable = true;
            return false;
        }

        state.paddedBounds.set(bounds);
        state.paddedBounds.inset(-pad, -pad);
        Canvas recording = state.node.beginRecording(w + 2 * pad, h + 2 * pad);
        boolean drawn;
        try {
            recording.translate(-state.paddedBounds.left, -state.paddedBounds.top);
            drawn = liveScreen.drawLensBackdrop(recording, state.paddedBounds, host, 0, 0);
        } finally {
            state.node.endRecording();
        }
        if (!drawn) {
            state.node.discardDisplayList();
            return false;
        }
        state.node.setAlpha(alpha / 255f);
        int save = canvas.save();
        try {
            canvas.translate(state.paddedBounds.left, state.paddedBounds.top);
            canvas.drawRenderNode(state.node);
        } finally {
            canvas.restoreToCount(save);
        }
        LiquidGlass.trackPosition(host);
        return true;
    }

    void release(View host) {
        if (host == null) {
            return;
        }
        RimState state = states.remove(host);
        if (state == null) {
            return;
        }
        if (state.attachRegistered) {
            host.removeOnAttachStateChangeListener(lifecycle);
            state.attachRegistered = false;
        }
        if (state.node != null) {
            state.node.discardDisplayList();
        }
        state.geometry = null;
    }

    void clear() {
        for (View view : new ArrayList<>(states.keySet())) {
            release(view);
        }
        states.clear();
    }

    private static void updateRim(RimState state, RimGeometry geometry) {
        int pad = geometry.pad();
        state.node.setPosition(0, 0, geometry.width() + 2 * pad, geometry.height() + 2 * pad);
        RuntimeShader lens = state.rimLens;
        lens.setFloatUniform("size", geometry.width(), geometry.height());
        lens.setFloatUniform("offset", -pad, -pad);
        lens.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                geometry.bottomRight(), geometry.bottomLeft());
        lens.setFloatUniform("refractionHeight", geometry.heightPx());
        lens.setFloatUniform("refractionAmount", -geometry.amountPx());
        lens.setFloatUniform("depthEffect", 1f);
        lens.setFloatUniform("chromaticAberration", geometry.dispersion());
        lens.setFloatUniform("featherStart", geometry.featherStart());
        lens.setFloatUniform("rimOpacity", geometry.rimOpacity());
        if (geometry.blurPx() != state.blurPx) {
            state.blurPx = geometry.blurPx();
            state.backdropEffect = state.blurPx > 0.5f
                    ? RenderEffect.createBlurEffect(state.blurPx, state.blurPx, state.vibrancy, Shader.TileMode.CLAMP)
                    : state.vibrancy;
        }
        RenderEffect optical = RenderEffect.createRuntimeShaderEffect(lens, "content");
        state.node.setRenderEffect(RenderEffect.createChainEffect(optical, state.backdropEffect));
        state.geometry = geometry;
    }

    private static boolean supportsShaders(Canvas canvas) {
        return Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated();
    }

    private static final class RimState {
        final Rect paddedBounds = new Rect();
        RenderNode node;
        RuntimeShader rimLens;
        RenderEffect vibrancy;
        float blurPx = -1f;
        RenderEffect backdropEffect;
        RimGeometry geometry;
        boolean unavailable;
        boolean attachRegistered;
    }

    private record RimGeometry(int width, int height, int pad, float topLeft, float topRight,
            float bottomRight, float bottomLeft, float heightPx, float amountPx, float dispersion,
            float blurPx, float featherStart, float rimOpacity) {}
}
