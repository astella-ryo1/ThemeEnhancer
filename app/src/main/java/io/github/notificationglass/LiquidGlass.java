package io.github.notificationglass;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

final class LiquidGlass {
    // Rounded-rectangle optics adapted from Kyant0/AndroidLiquidGlass (Apache-2.0).
    private static final String GEOMETRY = """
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
            """;

    private static final String LENS = """
            uniform shader content;
            uniform float2 size;
            uniform float2 offset;
            uniform float4 cornerRadii;
            uniform float refractionHeight;
            uniform float refractionAmount;
            uniform float depthEffect;
            uniform float chromaticAberration;
            uniform float2 tiltOffset;
            """ + GEOMETRY + """
            float circleMap(float x) {
                return 1.0 - sqrt(max(0.0, 1.0 - x * x));
            }

            half4 main(float2 coord) {
                float2 halfSize = size * 0.5;
                float2 centeredCoord = (coord + offset) - halfSize;
                float radius = radiusAt(centeredCoord, cornerRadii);
                float sd = sdRoundedRect(centeredCoord, halfSize, radius);
                if (sd >= 0.5) {
                    return half4(0.0);
                }
                float edgeAA = smoothstep(0.5, -0.75, sd);
                if (refractionHeight <= 0.001 || -sd >= refractionHeight) {
                    return content.eval(coord) * half(edgeAA);
                }
                sd = min(sd, 0.0);

                float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
                float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
                float2 grad = safeNormalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius)
                        + depthEffect * safeNormalize(centeredCoord + float2(0.0001)));
                float2 tiltedGrad = safeNormalize(grad + tiltOffset);

                float2 refractedCoord = coord + d * tiltedGrad;
                float dispersionIntensity = chromaticAberration * clamp((centeredCoord.x * centeredCoord.y)
                        / max(halfSize.x * halfSize.y, 1.0), -1.0, 1.0);
                float2 dispersedCoord = d * tiltedGrad * dispersionIntensity;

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

                return color * half(edgeAA);
            }
            """;

    private static final String ROUNDED_MASK = """
            uniform shader content;
            uniform float2 size;
            uniform float2 offset;
            uniform float4 cornerRadii;
            """ + GEOMETRY + """
            half4 main(float2 coord) {
                float2 halfSize = size * 0.5;
                float2 centeredCoord = (coord + offset) - halfSize;
                float radius = radiusAt(centeredCoord, cornerRadii);
                float sd = sdRoundedRect(centeredCoord, halfSize, radius);
                if (sd >= 0.5) {
                    return half4(0.0);
                }
                float edgeAA = smoothstep(0.5, -0.75, sd);
                return content.eval(coord) * half(edgeAA);
            }
            """;

    private static final String FLAT_GLASS_OVERLAY = """
            uniform float2 size;
            uniform float4 cornerRadii;
            uniform float density;
            uniform float night;
            uniform float tintScale;
            uniform float specScale;
            uniform float pressed;
            uniform float alpha;
            """ + GEOMETRY + """
            half4 over(half4 front, half4 back) {
                return front + back * (1.0 - front.a);
            }

            half4 main(float2 p) {
                float2 halfSize = size * 0.5;
                float2 coord = p - halfSize;
                float radius = radiusAt(coord, cornerRadii);
                float sd = sdRoundedRect(coord, halfSize, radius);
                if (sd >= 0.5) {
                    return half4(0.0);
                }
                float edgeAA = smoothstep(0.5, -0.75, sd);
                float y = clamp(p.y / max(size.y, 1.0), 0.0, 1.0);

                half4 result = half4(0.0);
                if (tintScale > 0.001) {
                    half4 d0 = half4(half3(0.369, 0.388, 0.447), half(0x24 / 255.0));
                    half4 d1 = half4(half3(0.0), half(0x10 / 255.0));
                    half4 d2 = half4(half3(0.0), half(0x19 / 255.0));
                    half4 d3 = half4(half3(0.369, 0.388, 0.447), half(0x26 / 255.0));
                    half4 darkFill;
                    if (y < 0.26) {
                        darkFill = mix(d0, d1, half(y / 0.26));
                    } else if (y < 0.72) {
                        darkFill = mix(d1, d2, half((y - 0.26) / 0.46));
                    } else {
                        darkFill = mix(d2, d3, half((y - 0.72) / 0.28));
                    }
                    half4 l0 = half4(half3(1.0), half(0x34 / 255.0));
                    half4 l1 = half4(half3(1.0), half(0x18 / 255.0));
                    half4 l2 = half4(half3(0.941, 0.961, 0.988), half(0x20 / 255.0));
                    half4 l3 = half4(half3(1.0), half(0x2c / 255.0));
                    half4 lightFill;
                    if (y < 0.26) {
                        lightFill = mix(l0, l1, half(y / 0.26));
                    } else if (y < 0.72) {
                        lightFill = mix(l1, l2, half((y - 0.26) / 0.46));
                    } else {
                        lightFill = mix(l2, l3, half((y - 0.72) / 0.28));
                    }
                    half4 fill = mix(lightFill, darkFill, half(night));
                    half fa = clamp(fill.a * half(tintScale), half(0.0), half(1.0));
                    result = half4(fill.rgb * fa, fa);
                }

                if (pressed > 0.5) {
                    half pa = half(0x18 / 255.0);
                    result = over(half4(half3(pa), pa), result);
                }

                if (specScale > 0.001) {
                    float inwardDp = max(0.0, -sd) / max(density, 0.5);
                    float rimMask = 1.0 - smoothstep(0.70, 1.30, inwardDp);
                    if (rimMask > 0.001) {
                        float rA;
                        if (y < 0.12) {
                            rA = mix(0xb0 / 255.0, 0x4c / 255.0, y / 0.12);
                        } else if (y < 0.88) {
                            rA = mix(0x4c / 255.0, 0x46 / 255.0, (y - 0.12) / 0.76);
                        } else {
                            rA = mix(0x46 / 255.0, 0x68 / 255.0, (y - 0.88) / 0.12);
                        }
                        half ra = clamp(half(rA * specScale * rimMask), half(0.0), half(1.0));
                        result = over(half4(half3(ra), ra), result);
                    }
                }
                return result * half(edgeAA * alpha);
            }
            """;

    private static final String SPECULAR = """
            uniform float2 size;
            uniform float4 cornerRadii;
            uniform float density;
            uniform float darkSurface;
            uniform float crossWindow;
            uniform float4 bodyTint;
            uniform float specularScale;
            uniform float2 lightDir;
            uniform float3 lightTint;
            uniform float lightIntensity;
            uniform float dynamicAmount;
            """ + GEOMETRY + """
            half4 layer(half3 rgb, float opacity) {
                half a = half(clamp(opacity, 0.0, 1.0));
                return half4(rgb * a, a);
            }

            half4 over(half4 front, half4 back) {
                return front + back * (1.0 - front.a);
            }

            half4 main(float2 p) {
                float2 halfSize = size * 0.5;
                float2 coord = p - halfSize;
                float radius = radiusAt(coord, cornerRadii);
                float sd = sdRoundedRect(coord, halfSize, radius);
                if (sd >= 0.5) {
                    return half4(0.0);
                }
                float edgeAA = smoothstep(0.5, -0.75, sd);
                float distanceDp = max(0.0, -sd) / density;
                float y = clamp(p.y / size.y, 0.0, 1.0);
                float veil = mix(mix(46.0, 8.0, min(y * 2.0, 1.0)),
                        30.0, max(0.0, y * 2.0 - 1.0));
                float darkVeil = mix(mix(18.0, 4.0, min(y * 2.0, 1.0)),
                        14.0, max(0.0, y * 2.0 - 1.0));
                float effSpec = specularScale * lightIntensity;
                half3 tint = half3(lightTint);
                half4 baseBody = layer(half3(bodyTint.rgb), float(bodyTint.a));
                float2 dir = safeNormalize(lightDir);
                float2 uv = coord / max(halfSize, float2(1.0));
                float proj = dot(uv, dir);
                float glareBand = exp(-pow((proj - 0.28) * 1.95, 2.0));
                float broadLit = clamp(0.5 + 0.5 * proj, 0.0, 1.0);
                float dynamicSheen = (glareBand * 0.15 + broadLit * 0.05)
                        * mix(1.0, 0.72, darkSurface) * dynamicAmount * effSpec;
                half4 sheen = layer(tint, mix(veil, darkVeil, darkSurface) * effSpec / 255.0 + dynamicSheen);
                half4 result = over(sheen, baseBody);
                if (distanceDp >= 6.0 || effSpec <= 0.001) {
                    return result * half(edgeAA);
                }

                float2 n = gradSdRoundedRect(coord, halfSize, radius);
                float primary = pow(max(dot(n, dir), 0.0), 2.2);
                float secondary = pow(max(dot(n, -dir), 0.0), 2.4);
                float spec = primary + 0.55 * secondary;
                float2 rimDir = safeNormalize(mix(n, safeNormalize(uv + float2(0.0001)), 0.62 * dynamicAmount));
                float dynPrimary = pow(max(dot(rimDir, dir), 0.0), 2.2);
                float dynSecondary = pow(max(dot(rimDir, -dir), 0.0), 3.0);
                float dynLight = 0.08 + 1.38 * dynPrimary + 0.32 * dynSecondary;
                float light = mix(0.26 + 0.74 * spec, dynLight, dynamicAmount);

                float shadow = max(n.y, 0.0) * (1.0 - smoothstep(0.8, 6.0, distanceDp));
                result = over(layer(mix(half3(0.094, 0.157, 0.235), half3(0.0), half(darkSurface)),
                        shadow * mix(16.0, 26.0, darkSurface) * specularScale / 255.0), result);
                float edge = 1.0 - smoothstep(0.65, 1.2, distanceDp);
                result = over(layer(half3(0.212, 0.29, 0.4),
                        edge * (1.0 - darkSurface) * specularScale * (40.0 / 255.0)), result);
                float crispBoost = mix(1.0, 1.22, dynamicAmount);
                float crisp = edge * light * mix(0.33, 0.90, darkSurface) * effSpec * crispBoost;
                float bloomOuter = mix(3.6, 5.0, dynamicAmount);
                float bloom = smoothstep(0.50, 1.2, distanceDp)
                        * (1.0 - smoothstep(1.2, bloomOuter, distanceDp)) * light * effSpec;
                result = over(layer(tint, crisp + bloom * mix(0.95, 0.66, darkSurface)), result);

                if (crossWindow > 0.5) {
                    half3 prism = mix(half3(0.48, 0.88, 1.0), half3(0.75, 0.62, 1.0),
                            half(clamp(n.x * 0.5 + 0.5, 0.0, 1.0)));
                    prism = mix(prism, half3(1.0, 0.78, 0.59), half(max(n.y, 0.0)));
                    float iridescence = (1.0 - smoothstep(0.4, 2.1, distanceDp)) * light * 0.25 * effSpec;
                    result = over(layer(prism * tint, iridescence), result);
                    float meniscus = max(-n.y, 0.0) * (1.0 - smoothstep(1.0, 5.0, distanceDp));
                    result = over(layer(tint, meniscus * 0.15 * effSpec), result);
                }
                return result * half(edgeAA);
            }
            """;

    // Drawing hooks run on the UI thread. Values hold no reference to their host view.
    private static final WeakHashMap<View, NodeState> STATES = new WeakHashMap<>();

    private LiquidGlass() {}

    interface BackdropSource {
        boolean draw(Canvas canvas, Rect paddedBounds);
    }

    interface Backdrop extends BackdropSource {}

    private static final class NodeState {
        final Rect paddedBounds = new Rect();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int[] viewLoc = new int[2];
        final int[] rootLoc = new int[2];
        final GlassDynamicLight.Sample lightSample = new GlassDynamicLight.Sample();
        RenderNode node;
        RuntimeShader lens;
        RuntimeShader roundedMask;
        RuntimeShader specular;
        RuntimeShader flatOverlay;
        RenderEffect vibrancy;
        float blurPx = -1f;
        RenderEffect backdropEffect;
        LensGeometry lensGeometry;
        SpecularGeometry specularGeometry;
        FlatMaskGeometry flatMaskGeometry;
        FlatOverlayGeometry flatOverlayGeometry;
        boolean lensUnavailable;
        boolean specularUnavailable;
        boolean flatOverlayUnavailable;
        RenderNode flatNode;
        RenderEffect flatEffect;
        float flatBlurPx = -1f;
        int flatWidth;
        int flatHeight;
        int flatPad = -1;
        boolean flatUnavailable;
        int lastRelX = Integer.MIN_VALUE;
        int lastRelY = Integer.MIN_VALUE;
        boolean trackingAttached;
        boolean recordingLens;
        boolean recordingFlat;
        ViewTreeObserver.OnPreDrawListener preDrawListener;
        View.OnAttachStateChangeListener attachListener;
    }

    static final class Slot {
        final NodeState state = new NodeState();
    }

    private record LensGeometry(int width, int height, int pad, float topLeft, float topRight,
            float bottomRight, float bottomLeft, float heightPx, float amountPx, float dispersion,
            float blurPx, float tiltOffsetX, float tiltOffsetY) {}

    private record FlatMaskGeometry(int width, int height, int pad, float topLeft, float topRight,
            float bottomRight, float bottomLeft, float blurPx) {}

    private record FlatOverlayGeometry(float width, float height, float topLeft, float topRight,
            float bottomRight, float bottomLeft, float density, boolean night, float tintScale,
            float specScale, boolean pressed, float alpha) {}

    private record SpecularGeometry(float width, float height, float topLeft, float topRight,
            float bottomRight, float bottomLeft, float density, boolean dark, boolean crossWindow,
            int bodyTint, float specularScale, float lightDirX, float lightDirY,
            float tintR, float tintG, float tintB, float lightIntensity, float dynamicAmount) {}

    static void setUniformRadius(float[] corners, float radius) {
        corners[0] = corners[1] = corners[2] = corners[3] = radius;
    }

    // Draw the backdrop pass first. Call drawSpecularOverlay after any foreground fill.
    static boolean drawRefractedBackdrop(Canvas canvas, View host, Rect bounds, float[] corners,
            Path clipPath, float blurDp, float refractionHeightDp, float refractionAmountDp,
            float chromaticAberration, int alpha, Backdrop backdropDrawer) {
        if (bounds.isEmpty() || alpha <= 0 || !supportsShaders(canvas)) {
            return false;
        }
        NodeState state = STATES.computeIfAbsent(host, ignored -> new NodeState());
        return drawRefractedBackdrop(state, canvas, host, bounds, corners, clipPath, blurDp,
                refractionHeightDp, refractionAmountDp, chromaticAberration, alpha, backdropDrawer);
    }

    static boolean drawRefractedBackdrop(Slot slot, Canvas canvas, View host, Rect bounds, float[] corners,
            Path clipPath, float blurDp, float refractionHeightDp, float refractionAmountDp,
            float chromaticAberration, int alpha, Backdrop backdropDrawer) {
        if (slot == null || bounds.isEmpty() || alpha <= 0 || !supportsShaders(canvas)) {
            return false;
        }
        return drawRefractedBackdrop(slot.state, canvas, host, bounds, corners, clipPath, blurDp,
                refractionHeightDp, refractionAmountDp, chromaticAberration, alpha, backdropDrawer);
    }

    static int computeLensPad(float blurPx, float amountPx, float dispersion, float tiltX, float tiltY) {
        // With depthEffect=1 the untilted unit gradient points inward on both axes.
        // A tilt can turn it outward by at most asin(|tilt|). The outermost red/blue
        // sample travels (1 + dispersion) times as far as the central ray.
        float tilt = Math.min(1f, (float) Math.sqrt(tiltX * tiltX + tiltY * tiltY));
        float spread = Math.abs(dispersion);
        float outward = Math.max(tilt * (1f + spread), spread - 1f);
        return (int) Math.ceil(Math.max(0f, blurPx) * 1.25f + Math.abs(amountPx) * outward) + 4;
    }

    private static boolean drawRefractedBackdrop(NodeState state, Canvas canvas, View host, Rect bounds,
            float[] corners, Path clipPath, float blurDp, float refractionHeightDp,
            float refractionAmountDp, float chromaticAberration, int alpha, Backdrop backdropDrawer) {
        if (state.lensUnavailable) {
            return false;
        }
        MaterialParams mp = MaterialParams.current();
        GlassDynamicLight.onHostDraw(host, mp);
        GlassDynamicLight.sample(mp, state.lightSample);
        float blurScale = mp.glassBlur() / 100f;
        float refractionScale = mp.glassRefraction() / 100f;
        float dispersionScale = mp.glassDispersion() / 100f;
        float effectiveBlurDp = blurDp * blurScale;
        float effectiveHeightDp = refractionHeightDp * refractionScale;
        float effectiveAmountDp = refractionAmountDp * refractionScale;
        float effectiveDispersion = chromaticAberration * dispersionScale;
        float density = host.getResources().getDisplayMetrics().density;
        int w = bounds.width();
        int h = bounds.height();
        float shortSide = Math.min(w, h);
        float blurPx = effectiveBlurDp * density;
        float heightPx = Math.min(effectiveHeightDp * density, shortSide * .46f);
        float amountPx = Math.min(effectiveAmountDp * density, shortSide * .42f);
        float limit = shortSide * .5f;
        float tiltX = amountPx > 0.001f ? Math.round(state.lightSample.tiltOffsetX * 200f) / 200f : 0f;
        float tiltY = amountPx > 0.001f ? Math.round(state.lightSample.tiltOffsetY * 200f) / 200f : 0f;
        int pad = computeLensPad(blurPx, amountPx, effectiveDispersion, tiltX, tiltY);
        LensGeometry geometry = new LensGeometry(w, h, pad,
                Math.min(corners[0], limit), Math.min(corners[1], limit),
                Math.min(corners[2], limit), Math.min(corners[3], limit),
                heightPx, amountPx, effectiveDispersion, blurPx, tiltX, tiltY);
        try {
            if (state.node == null) {
                state.node = new RenderNode("Liquid glass backdrop");
                state.node.setClipToBounds(true);
                state.lens = new RuntimeShader(LENS);
                ColorMatrix saturation = new ColorMatrix();
                saturation.setSaturation(1.5f);
                state.vibrancy = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(saturation));
            }
            if (!geometry.equals(state.lensGeometry)) {
                updateLens(state, geometry);
            }
        } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
            state.lensUnavailable = true;
            return false;
        }
        if (state.recordingLens) {
            return false;
        }
        state.paddedBounds.set(bounds);
        state.paddedBounds.inset(-pad, -pad);
        state.recordingLens = true;
        Canvas recording = null;
        boolean drawn = false;
        try {
            recording = state.node.beginRecording(w + 2 * pad, h + 2 * pad);
            recording.translate(-state.paddedBounds.left, -state.paddedBounds.top);
            drawn = backdropDrawer.draw(recording, state.paddedBounds);
        } catch (IllegalStateException error) {
            return false;
        } finally {
            if (recording != null) {
                state.node.endRecording();
            }
            state.recordingLens = false;
        }
        if (!drawn) {
            return false;
        }
        state.node.setAlpha(alpha / 255f);
        int save = canvas.save();
        try {
            canvas.clipRect(bounds);
            canvas.translate(state.paddedBounds.left, state.paddedBounds.top);
            canvas.drawRenderNode(state.node);
        } finally {
            canvas.restoreToCount(save);
        }
        trackPosition(host);
        return true;
    }

    static void trackPosition(View host) {
        if (host == null || !host.isAttachedToWindow()) {
            return;
        }
        NodeState state = STATES.computeIfAbsent(host, ignored -> new NodeState());
        readRelativePosition(host, state);
        if (state.trackingAttached) {
            return;
        }
        final WeakReference<View> hostRef = new WeakReference<>(host);
        ViewTreeObserver.OnPreDrawListener preDraw = () -> {
            View v = hostRef.get();
            if (v == null || !v.isAttachedToWindow()) {
                return true;
            }
            NodeState st = STATES.get(v);
            if (st == null || !st.trackingAttached) {
                return true;
            }
            if (readRelativePosition(v, st)) {
                v.invalidate();
            }
            return true;
        };
        View.OnAttachStateChangeListener attach = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                detachTracker(v);
            }
        };
        state.preDrawListener = preDraw;
        state.attachListener = attach;
        state.trackingAttached = true;
        host.getViewTreeObserver().addOnPreDrawListener(preDraw);
        host.addOnAttachStateChangeListener(attach);
    }

    private static boolean readRelativePosition(View host, NodeState state) {
        host.getLocationInWindow(state.viewLoc);
        View root = host.getRootView();
        if (root != null) {
            root.getLocationInWindow(state.rootLoc);
        } else {
            state.rootLoc[0] = 0;
            state.rootLoc[1] = 0;
        }
        int relX = state.viewLoc[0] - state.rootLoc[0] - host.getScrollX();
        int relY = state.viewLoc[1] - state.rootLoc[1] - host.getScrollY();
        boolean changed = state.lastRelX != Integer.MIN_VALUE
                && (relX != state.lastRelX || relY != state.lastRelY);
        state.lastRelX = relX;
        state.lastRelY = relY;
        return changed;
    }

    private static void detachTracker(View host) {
        if (host == null) {
            return;
        }
        GlassDynamicLight.onHostDetached(host);
        NodeState state = STATES.get(host);
        if (state == null) {
            return;
        }
        if (state.preDrawListener != null) {
            ViewTreeObserver vto = host.getViewTreeObserver();
            if (vto.isAlive()) {
                vto.removeOnPreDrawListener(state.preDrawListener);
            }
        }
        if (state.attachListener != null) {
            host.removeOnAttachStateChangeListener(state.attachListener);
        }
        state.preDrawListener = null;
        state.attachListener = null;
        state.trackingAttached = false;
        state.lastRelX = Integer.MIN_VALUE;
        state.lastRelY = Integer.MIN_VALUE;
    }

    private static void updateLens(NodeState state, LensGeometry geometry) {
        int pad = geometry.pad();
        state.node.setPosition(0, 0, geometry.width() + 2 * pad, geometry.height() + 2 * pad);
        RuntimeShader lens = state.lens;
        lens.setFloatUniform("size", geometry.width(), geometry.height());
        lens.setFloatUniform("offset", -pad, -pad);
        lens.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                geometry.bottomRight(), geometry.bottomLeft());
        lens.setFloatUniform("refractionHeight", geometry.heightPx());
        lens.setFloatUniform("refractionAmount", -geometry.amountPx());
        lens.setFloatUniform("depthEffect", 1f);
        lens.setFloatUniform("chromaticAberration", geometry.dispersion());
        lens.setFloatUniform("tiltOffset", geometry.tiltOffsetX(), geometry.tiltOffsetY());
        if (geometry.blurPx() != state.blurPx) {
            state.blurPx = geometry.blurPx();
            state.backdropEffect = state.blurPx > .5f
                    ? RenderEffect.createBlurEffect(state.blurPx, state.blurPx, state.vibrancy, Shader.TileMode.CLAMP)
                    : null;
        }
        RenderEffect optical;
        if (geometry.heightPx() > 0.001f && geometry.amountPx() > 0.001f) {
            optical = RenderEffect.createRuntimeShaderEffect(lens, "content");
        } else {
            if (state.roundedMask == null) {
                state.roundedMask = new RuntimeShader(ROUNDED_MASK);
            }
            RuntimeShader mask = state.roundedMask;
            mask.setFloatUniform("size", geometry.width(), geometry.height());
            mask.setFloatUniform("offset", -pad, -pad);
            mask.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                    geometry.bottomRight(), geometry.bottomLeft());
            optical = RenderEffect.createRuntimeShaderEffect(mask, "content");
        }
        RenderEffect finalEffect = state.backdropEffect != null
                ? RenderEffect.createChainEffect(optical, state.backdropEffect)
                : optical;
        state.node.setRenderEffect(finalEffect);
        state.lensGeometry = geometry;
    }

    static void drawSpecularOverlay(Canvas canvas, View host, Rect bounds, float[] corners,
            Path clipPath, boolean darkSurface, boolean crossWindowOverlay, int alpha) {
        drawSpecularOverlay(canvas, host, bounds, corners, clipPath, darkSurface, crossWindowOverlay, alpha, 0);
    }

    static void drawSpecularOverlay(Canvas canvas, View host, Rect bounds, float[] corners,
            Path clipPath, boolean darkSurface, boolean crossWindowOverlay, int alpha, int bodyTint) {
        if (bounds.isEmpty() || alpha <= 0) {
            return;
        }
        NodeState state = STATES.computeIfAbsent(host, ignored -> new NodeState());
        drawSpecularOverlay(state, canvas, host, bounds, corners, clipPath, darkSurface,
                crossWindowOverlay, alpha, bodyTint);
    }

    static void drawSpecularOverlay(Slot slot, Canvas canvas, View host, Rect bounds, float[] corners,
            Path clipPath, boolean darkSurface, boolean crossWindowOverlay, int alpha, int bodyTint) {
        if (slot == null || bounds.isEmpty() || alpha <= 0) {
            return;
        }
        drawSpecularOverlay(slot.state, canvas, host, bounds, corners, clipPath, darkSurface,
                crossWindowOverlay, alpha, bodyTint);
    }

    private static void drawSpecularOverlay(NodeState state, Canvas canvas, View host, Rect bounds,
            float[] corners, Path clipPath, boolean darkSurface, boolean crossWindowOverlay,
            int alpha, int bodyTint) {
        MaterialParams mp = MaterialParams.current();
        int effectiveTint = mp.scaleTintArgb(bodyTint);
        float specScale = mp.glassSpecular() / 100f;
        GlassDynamicLight.onHostDraw(host, mp);
        GlassDynamicLight.sample(mp, state.lightSample);
        float density = host.getResources().getDisplayMetrics().density;
        Paint paint = state.paint;
        int save = canvas.save();
        try {
            paint.setAlpha(alpha);
            float w = bounds.width();
            float h = bounds.height();
            boolean drewShader = false;
            if (supportsShaders(canvas) && !state.specularUnavailable) {
                try {
                    if (state.specular == null) {
                        state.specular = new RuntimeShader(SPECULAR);
                    }
                    RuntimeShader shader = state.specular;
                    float limit = Math.min(w, h) * .5f;
                    GlassDynamicLight.Sample light = state.lightSample;
                    SpecularGeometry geometry = new SpecularGeometry(w, h, Math.min(corners[0], limit),
                            Math.min(corners[1], limit), Math.min(corners[2], limit), Math.min(corners[3], limit),
                            density, darkSurface, crossWindowOverlay, effectiveTint, specScale,
                            light.lightDirX, light.lightDirY, light.tintR, light.tintG, light.tintB,
                            light.intensity, light.dynamicAmount);
                    if (!geometry.equals(state.specularGeometry)) {
                        shader.setFloatUniform("size", geometry.width(), geometry.height());
                        shader.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                                geometry.bottomRight(), geometry.bottomLeft());
                        shader.setFloatUniform("density", geometry.density());
                        shader.setFloatUniform("darkSurface", geometry.dark() ? 1f : 0f);
                        shader.setFloatUniform("crossWindow", geometry.crossWindow() ? 1f : 0f);
                        shader.setFloatUniform("bodyTint",
                                ((effectiveTint >>> 16) & 0xff) / 255f,
                                ((effectiveTint >>> 8) & 0xff) / 255f,
                                (effectiveTint & 0xff) / 255f,
                                ((effectiveTint >>> 24) & 0xff) / 255f);
                        shader.setFloatUniform("specularScale", geometry.specularScale());
                        shader.setFloatUniform("lightDir", geometry.lightDirX(), geometry.lightDirY());
                        shader.setFloatUniform("lightTint", geometry.tintR(), geometry.tintG(), geometry.tintB());
                        shader.setFloatUniform("lightIntensity", geometry.lightIntensity());
                        shader.setFloatUniform("dynamicAmount", geometry.dynamicAmount());
                        state.specularGeometry = geometry;
                    }
                    canvas.translate(bounds.left, bounds.top);
                    paint.setShader(shader);
                    canvas.drawRect(0, 0, w, h, paint);
                    drewShader = true;
                } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
                    state.specularUnavailable = true;
                }
            }
            if (!drewShader) {
                canvas.clipPath(clipPath);
                canvas.translate(bounds.left, bounds.top);
                if ((effectiveTint >>> 24) > 0) {
                    paint.setShader(null);
                    paint.setColor(effectiveTint);
                    paint.setAlpha(((effectiveTint >>> 24) & 0xff) * alpha / 255);
                    canvas.drawRect(0, 0, w, h, paint);
                    paint.setAlpha(alpha);
                }
                float fallbackSpec = specScale * state.lightSample.intensity;
                if (fallbackSpec > 0.01f) {
                    paint.setAlpha(Math.min(255, Math.round(alpha * Math.min(1.5f, fallbackSpec))));
                    paint.setShader(new LinearGradient(0, 0, 0, h, darkSurface
                            ? new int[]{0x12ffffff, 0x04ffffff, 0x0effffff}
                            : new int[]{0x2effffff, 0x08ffffff, 0x1effffff}, null, Shader.TileMode.CLAMP));
                    canvas.drawRect(0, 0, w, h, paint);
                    canvas.translate(-bounds.left, -bounds.top);
                    paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                            0xcaffffff, 0x68ffffff, Shader.TileMode.CLAMP));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.2f * density);
                    canvas.drawPath(clipPath, paint);
                }
            }
        } finally {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            canvas.restoreToCount(save);
        }
        drawGlassGrain(canvas, bounds, clipPath, alpha);
    }

    private static final int GRAIN_SIZE = 64;
    private static Paint grainPaint;
    private static BitmapShader grainShader;

    private static Paint grainPaint() {
        if (grainPaint == null) {
            grainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        return grainPaint;
    }

    private static BitmapShader getGrainShader() {
        if (grainShader == null) {
            int[] pixels = new int[GRAIN_SIZE * GRAIN_SIZE];
            int seed = 0x6d2b79f5;
            for (int i = 0; i < pixels.length; i++) {
                seed ^= seed << 13;
                seed ^= seed >>> 17;
                seed ^= seed << 5;
                int v = (seed & 1) == 0 ? 0xff : 0x00;
                int a = ((seed >>> 8) & 0xff) * 112 / 255;
                pixels[i] = (a << 24) | (v << 16) | (v << 8) | v;
            }
            Bitmap bmp = Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888);
            grainShader = new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        }
        return grainShader;
    }

    static void drawGlassGrain(Canvas canvas, Rect bounds, Path shape, int alpha) {
        int grainPct = MaterialParams.current().glassGrain();
        if (grainPct <= 0 || bounds == null || bounds.isEmpty() || alpha <= 0) {
            return;
        }
        int scaledAlpha = Math.max(0, Math.min(255, Math.round(alpha * (grainPct / 100f))));
        if (scaledAlpha <= 0) {
            return;
        }
        Paint p = grainPaint();
        p.setShader(getGrainShader());
        p.setAlpha(scaledAlpha);
        if (shape != null && !shape.isEmpty()) {
            canvas.drawPath(shape, p);
        } else {
            canvas.drawRect(bounds, p);
        }
    }

    static boolean drawFlatGlassBackdrop(Canvas canvas, View host, Rect bounds, Path shape,
            int alpha, BackdropSource source) {
        return drawFlatGlassBackdrop(canvas, host, bounds, null, shape, alpha, source);
    }

    static boolean drawFlatGlassBackdrop(Canvas canvas, View host, Rect bounds, float[] corners,
            Path shape, int alpha, BackdropSource source) {
        if (host == null || bounds == null || bounds.isEmpty() || alpha <= 0 || source == null) {
            return false;
        }
        boolean hasCorners = corners != null && corners.length >= 4;
        if (!hasCorners && (shape == null || shape.isEmpty())) {
            return false;
        }
        int blurPct = MaterialParams.current().glassBlur();
        boolean useShaderMask = hasCorners && supportsShaders(canvas);
        if (useShaderMask) {
            NodeState state = STATES.computeIfAbsent(host, ignored -> new NodeState());
            if (!state.flatUnavailable) {
                float density = host.getResources().getDisplayMetrics().density;
                int w = bounds.width();
                int h = bounds.height();
                float blurPx = blurPct > 0 ? Math.max(1f, 10f * (blurPct / 100f) * density) : 0f;
                int pad = (int) Math.ceil(blurPx) + 2;
                float limit = Math.min(w, h) * 0.5f;
                FlatMaskGeometry geometry = new FlatMaskGeometry(w, h, pad,
                        Math.min(corners[0], limit), Math.min(corners[1], limit),
                        Math.min(corners[2], limit), Math.min(corners[3], limit), blurPx);
                try {
                    if (state.flatNode == null) {
                        state.flatNode = new RenderNode("Flat glass backdrop");
                        state.flatNode.setClipToBounds(true);
                    }
                    if (state.roundedMask == null) {
                        state.roundedMask = new RuntimeShader(ROUNDED_MASK);
                    }
                    if (!geometry.equals(state.flatMaskGeometry)) {
                        state.flatNode.setPosition(0, 0, w + 2 * pad, h + 2 * pad);
                        state.flatWidth = w;
                        state.flatHeight = h;
                        state.flatPad = pad;
                        RuntimeShader mask = state.roundedMask;
                        mask.setFloatUniform("size", w, h);
                        mask.setFloatUniform("offset", -pad, -pad);
                        mask.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                                geometry.bottomRight(), geometry.bottomLeft());
                        RenderEffect maskEffect = RenderEffect.createRuntimeShaderEffect(mask, "content");
                        if (blurPx > 0.5f) {
                            if (state.flatBlurPx != blurPx || state.flatEffect == null) {
                                state.flatBlurPx = blurPx;
                                state.flatEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
                            }
                            state.flatNode.setRenderEffect(RenderEffect.createChainEffect(maskEffect, state.flatEffect));
                        } else {
                            state.flatBlurPx = 0f;
                            state.flatEffect = null;
                            state.flatNode.setRenderEffect(maskEffect);
                        }
                        state.flatMaskGeometry = geometry;
                    }
                } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
                    state.flatUnavailable = true;
                    return drawFlatGlassBackdropFallback(canvas, host, bounds, shape, alpha, blurPct, source);
                }
                if (state.recordingFlat) {
                    return false;
                }
                state.paddedBounds.set(bounds);
                state.paddedBounds.inset(-pad, -pad);
                state.recordingFlat = true;
                Canvas recording = null;
                boolean drawn = false;
                try {
                    recording = state.flatNode.beginRecording(w + 2 * pad, h + 2 * pad);
                    recording.translate(-state.paddedBounds.left, -state.paddedBounds.top);
                    drawn = source.draw(recording, state.paddedBounds);
                } catch (IllegalStateException error) {
                    return false;
                } finally {
                    if (recording != null) {
                        state.flatNode.endRecording();
                    }
                    state.recordingFlat = false;
                }
                if (!drawn) {
                    return false;
                }
                state.flatNode.setAlpha(alpha / 255f);
                int save = canvas.save();
                try {
                    canvas.clipRect(bounds);
                    canvas.translate(state.paddedBounds.left, state.paddedBounds.top);
                    canvas.drawRenderNode(state.flatNode);
                } finally {
                    canvas.restoreToCount(save);
                }
                trackPosition(host);
                return true;
            }
        }
        if (shape == null || shape.isEmpty()) {
            return false;
        }
        return drawFlatGlassBackdropFallback(canvas, host, bounds, shape, alpha, blurPct, source);
    }

    private static boolean drawFlatGlassBackdropFallback(Canvas canvas, View host, Rect bounds,
            Path shape, int alpha, int blurPct, BackdropSource source) {
        if (shape == null || shape.isEmpty()) {
            return false;
        }
        if (blurPct <= 0) {
            int save = alpha < 255
                    ? canvas.saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, alpha)
                    : canvas.save();
            boolean drawn = false;
            try {
                canvas.clipPath(shape);
                drawn = source.draw(canvas, bounds);
            } finally {
                canvas.restoreToCount(save);
            }
            if (drawn) {
                trackPosition(host);
            }
            return drawn;
        }
        if (!supportsShaders(canvas)) {
            return false;
        }
        NodeState state = STATES.computeIfAbsent(host, ignored -> new NodeState());
        if (state.flatUnavailable) {
            return false;
        }
        float density = host.getResources().getDisplayMetrics().density;
        int w = bounds.width();
        int h = bounds.height();
        float blurPx = Math.max(1f, 10f * (blurPct / 100f) * density);
        int pad = (int) Math.ceil(blurPx) + 2;
        try {
            if (state.flatNode == null) {
                state.flatNode = new RenderNode("Flat glass backdrop");
                state.flatNode.setClipToBounds(true);
            }
            if (state.flatWidth != w || state.flatHeight != h || state.flatPad != pad) {
                state.flatNode.setPosition(0, 0, w + 2 * pad, h + 2 * pad);
                state.flatWidth = w;
                state.flatHeight = h;
                state.flatPad = pad;
            }
            if (state.flatBlurPx != blurPx || state.flatEffect == null || state.flatMaskGeometry != null) {
                state.flatBlurPx = blurPx;
                state.flatMaskGeometry = null;
                state.flatEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP);
                state.flatNode.setRenderEffect(state.flatEffect);
            }
        } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
            state.flatUnavailable = true;
            return false;
        }
        if (state.recordingFlat) {
            return false;
        }
        state.paddedBounds.set(bounds);
        state.paddedBounds.inset(-pad, -pad);
        state.recordingFlat = true;
        Canvas recording = null;
        boolean drawn = false;
        try {
            recording = state.flatNode.beginRecording(w + 2 * pad, h + 2 * pad);
            recording.translate(-state.paddedBounds.left, -state.paddedBounds.top);
            drawn = source.draw(recording, state.paddedBounds);
        } catch (IllegalStateException error) {
            return false;
        } finally {
            if (recording != null) {
                state.flatNode.endRecording();
            }
            state.recordingFlat = false;
        }
        if (!drawn) {
            return false;
        }
        state.flatNode.setAlpha(alpha / 255f);
        int save = canvas.save();
        try {
            canvas.clipPath(shape);
            canvas.translate(state.paddedBounds.left, state.paddedBounds.top);
            canvas.drawRenderNode(state.flatNode);
        } finally {
            canvas.restoreToCount(save);
        }
        trackPosition(host);
        return true;
    }

    private static final float[] CAPSULE_CORNERS = new float[4];
    private static Paint flatGlassPaint;
    private static Paint flatGlassPaint() {
        if (flatGlassPaint == null) {
            flatGlassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        }
        return flatGlassPaint;
    }
    private static int flatGlassGradTop = Integer.MIN_VALUE;
    private static int flatGlassGradBottom = Integer.MIN_VALUE;
    private static int flatGlassTint = Integer.MIN_VALUE;
    private static int flatGlassSpecular = Integer.MIN_VALUE;
    private static int flatGlassNight = Integer.MIN_VALUE;
    private static LinearGradient flatGlassFillShader;
    private static LinearGradient flatGlassRimShader;

    private static int scaleArgbAlpha(int argb, float scale) {
        int a = Math.max(0, Math.min(255, Math.round(((argb >>> 24) & 0xff) * scale)));
        return (a << 24) | (argb & 0x00ffffff);
    }

    static void drawFlatGlassOverlay(Canvas canvas, View view, Rect bounds, Path shape, int alpha, boolean pressed) {
        drawFlatGlassOverlay(canvas, view, bounds, null, shape, alpha, pressed);
    }

    static void drawFlatGlassOverlay(Canvas canvas, View view, Rect bounds, float[] corners,
            Path shape, int alpha, boolean pressed) {
        if (bounds == null || bounds.isEmpty() || alpha <= 0) {
            return;
        }
        boolean hasCorners = corners != null && corners.length >= 4;
        if (!hasCorners && (shape == null || shape.isEmpty())) {
            return;
        }
        MaterialParams mp = MaterialParams.current();
        int tintPct = mp.glassTint();
        int specPct = mp.glassSpecular();
        boolean night = view != null && ThemeBackgrounds.systemNight(view.getResources());
        float density = view != null ? view.getResources().getDisplayMetrics().density : 1f;
        if (hasCorners && view != null && supportsShaders(canvas)) {
            NodeState state = STATES.computeIfAbsent(view, ignored -> new NodeState());
            if (!state.flatOverlayUnavailable) {
                float w = bounds.width();
                float h = bounds.height();
                float limit = Math.min(w, h) * 0.5f;
                FlatOverlayGeometry geometry = new FlatOverlayGeometry(w, h,
                        Math.min(corners[0], limit), Math.min(corners[1], limit),
                        Math.min(corners[2], limit), Math.min(corners[3], limit),
                        density, night, tintPct / 100f, specPct / 100f, pressed, alpha / 255f);
                try {
                    if (state.flatOverlay == null) {
                        state.flatOverlay = new RuntimeShader(FLAT_GLASS_OVERLAY);
                    }
                    RuntimeShader shader = state.flatOverlay;
                    if (!geometry.equals(state.flatOverlayGeometry)) {
                        shader.setFloatUniform("size", geometry.width(), geometry.height());
                        shader.setFloatUniform("cornerRadii", geometry.topLeft(), geometry.topRight(),
                                geometry.bottomRight(), geometry.bottomLeft());
                        shader.setFloatUniform("density", geometry.density());
                        shader.setFloatUniform("night", geometry.night() ? 1f : 0f);
                        shader.setFloatUniform("tintScale", geometry.tintScale());
                        shader.setFloatUniform("specScale", geometry.specScale());
                        shader.setFloatUniform("pressed", geometry.pressed() ? 1f : 0f);
                        shader.setFloatUniform("alpha", geometry.alpha());
                        state.flatOverlayGeometry = geometry;
                    }
                    Paint paint = state.paint;
                    int save = canvas.save();
                    try {
                        canvas.translate(bounds.left, bounds.top);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setAlpha(255);
                        paint.setShader(shader);
                        canvas.drawRect(0, 0, w, h, paint);
                    } finally {
                        paint.setShader(null);
                        canvas.restoreToCount(save);
                    }
                    drawGlassGrain(canvas, bounds, shape, alpha);
                    return;
                } catch (IllegalArgumentException | IllegalStateException | LinkageError error) {
                    state.flatOverlayUnavailable = true;
                }
            }
        }
        if (shape == null || shape.isEmpty()) {
            return;
        }
        int nightKey = night ? 1 : 0;
        if (flatGlassFillShader == null || flatGlassGradTop != bounds.top || flatGlassGradBottom != bounds.bottom
                || flatGlassTint != tintPct || flatGlassSpecular != specPct || flatGlassNight != nightKey) {
            flatGlassGradTop = bounds.top;
            flatGlassGradBottom = bounds.bottom;
            flatGlassTint = tintPct;
            flatGlassSpecular = specPct;
            flatGlassNight = nightKey;
            float tintScale = tintPct / 100f;
            float specScale = specPct / 100f;
            flatGlassFillShader = new LinearGradient(0, bounds.top, 0, bounds.bottom,
                    night ? new int[]{
                            scaleArgbAlpha(0x245e6372, tintScale),
                            scaleArgbAlpha(0x10000000, tintScale),
                            scaleArgbAlpha(0x19000000, tintScale),
                            scaleArgbAlpha(0x265e6372, tintScale)
                    } : new int[]{
                            scaleArgbAlpha(0x34ffffff, tintScale),
                            scaleArgbAlpha(0x18ffffff, tintScale),
                            scaleArgbAlpha(0x20f0f5fc, tintScale),
                            scaleArgbAlpha(0x2cffffff, tintScale)
                    },
                    new float[]{0f, .26f, .72f, 1f}, Shader.TileMode.CLAMP);
            flatGlassRimShader = new LinearGradient(0, bounds.top, 0, bounds.bottom,
                    new int[]{
                            scaleArgbAlpha(0xb0ffffff, specScale),
                            scaleArgbAlpha(0x4cffffff, specScale),
                            scaleArgbAlpha(0x46ffffff, specScale),
                            scaleArgbAlpha(0x68ffffff, specScale)
                    },
                    new float[]{0f, .12f, .88f, 1f}, Shader.TileMode.CLAMP);
        }
        Paint fgPaint = flatGlassPaint();
        try {
            if (tintPct > 0) {
                fgPaint.setStyle(Paint.Style.FILL);
                fgPaint.setShader(flatGlassFillShader);
                fgPaint.setAlpha(alpha);
                canvas.drawPath(shape, fgPaint);
                fgPaint.setShader(null);
            }
            if (pressed) {
                fgPaint.setStyle(Paint.Style.FILL);
                fgPaint.setColor(0x18ffffff);
                fgPaint.setAlpha(0x18 * alpha / 255);
                canvas.drawPath(shape, fgPaint);
            }
            drawGlassGrain(canvas, bounds, shape, alpha);
            if (specPct > 0) {
                int save = canvas.save();
                try {
                    canvas.clipPath(shape);
                    fgPaint.setStyle(Paint.Style.STROKE);
                    fgPaint.setStrokeWidth(2.0f * density);
                    fgPaint.setShader(flatGlassRimShader);
                    fgPaint.setAlpha(alpha);
                    canvas.drawPath(shape, fgPaint);
                } finally {
                    canvas.restoreToCount(save);
                }
            }
        } finally {
            fgPaint.setShader(null);
        }
    }

    static void drawLiquidCapsule(Canvas canvas, View view, LockWallpaper follow, Rect bounds,
            Path shape, float radius) {
        if (bounds == null || bounds.isEmpty() || shape == null || shape.isEmpty() || follow == null) {
            return;
        }
        float limit = Math.min(bounds.width(), bounds.height()) * .5f;
        float corner = radius > 0f ? Math.min(radius, limit) : limit;
        setUniformRadius(CAPSULE_CORNERS, corner);
        int backdropAlpha = Math.round(follow.shadeGlassOpacity(255) * 0.42f);
        if (follow.cardMode() == SurfaceOptions.FLAT_GLASS) {
            follow.observeView(view);
            if (backdropAlpha > 0 && follow.supportsGlassSampling()) {
                boolean dim = follow.isWindowDimmed(view);
                drawFlatGlassBackdrop(canvas, view, bounds, CAPSULE_CORNERS, shape, backdropAlpha,
                        (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
            }
            drawFlatGlassOverlay(canvas, view, bounds, CAPSULE_CORNERS, shape, 255, false);
            return;
        }
        follow.observeView(view);
        boolean dim = follow.isWindowDimmed(view);
        boolean refracted = backdropAlpha > 0 && drawRefractedBackdrop(canvas, view, bounds, CAPSULE_CORNERS, shape,
                9f, 20f, 22f, .34f, backdropAlpha,
                (c, b) -> follow.drawPageLensBackdrop(c, b, view, dim, 255, true));
        if (!refracted && backdropAlpha > 0) {
            int save = canvas.save();
            try {
                canvas.clipPath(shape);
                follow.drawCardBackdrop(canvas, bounds, view);
            } finally {
                canvas.restoreToCount(save);
            }
        }
        drawSpecularOverlay(canvas, view, bounds, CAPSULE_CORNERS, shape, true, !refracted && backdropAlpha > 0, 255, 0x46101826);
    }

    private static boolean supportsShaders(Canvas canvas) {
        return Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated();
    }
}
