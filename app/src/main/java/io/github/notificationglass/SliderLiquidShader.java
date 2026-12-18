package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RuntimeShader;

final class SliderLiquidShader {
    private static final String SOURCE = """
            uniform float4 box;
            uniform float4 axis;
            uniform float4 waves;
            uniform float4 optics;
            uniform float2 light;
            layout(color) uniform half4 shallow;
            layout(color) uniform half4 deep;

            half4 main(float2 xy) {
                float2 q = xy - box.xy;
                float u = dot(q, float2(axis.y, -axis.x));
                float v = dot(q, axis.xy);
                float c = cos(1.57079633 * (1.0 + u / axis.z));
                float a = waves.y * c;
                float b = waves.z * (2.0*c*c - 1.0);
                float d = v - waves.x - a - b;
                float dp = optics.x;
                float2 e = abs(q) - box.zw + float2(waves.w);
                float wall = max(0.0, waves.w - length(max(e, float2(0.0))) - min(max(e.x, e.y), 0.0));
                float rim = pow(max(0.0, 1.0 - wall / (5.0*dp)), 5.0);
                float lip = max(0.0, d/dp - 1.2*exp(-wall/(3.0*dp)));
                float glint = exp(-lip*lip) * light.x;
                float shade = exp(-abs(lip - 1.65)*2.0) * light.x;
                float rear = (v - waves.x + .48*a - .8*b)/dp - 2.8;
                float caustic = exp(-abs(rear)) * light.x;
                float bend = optics.y * (a - b + dp*caustic);
                float t = clamp((d + bend) / max(axis.w - waves.x, dp), 0.0, 1.0);
                float4 col = mix(float4(shallow), float4(deep), t);
                float spec = optics.w * (.42*glint + .18*rim + .13*caustic) * light.y;
                col.rgb = mix(col.rgb * (1.0 - .14*shade), float3(1.0), min(1.0, spec));
                col.rgb += float3(.025, 0.0, -.025) * optics.z * (glint - caustic);
                return half4(clamp(col.rgb, 0.0, 1.0) * col.a, col.a);
            }
            """;
    private static boolean failed;
    private RuntimeShader shader;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int top, bottom;

    boolean draw(Canvas canvas, Path liquid, SliderLiquidGeometry g, float cx, float cy,
            float radius, float density, int start, int end, boolean full, boolean night,
            MaterialParams params) {
        if (failed || !canvas.isHardwareAccelerated()) return false;
        try {
            if (shader == null) {
                shader = new RuntimeShader(SOURCE);
                paint.setShader(shader);
            }
            if (top != start || bottom != end) {
                shader.setColorUniform("shallow", start);
                shader.setColorUniform("deep", end);
                top = start;
                bottom = end;
            }
            shader.setFloatUniform("box", cx, cy, cx, cy);
            shader.setFloatUniform("axis", g.nx, g.ny, g.span, g.depth);
            shader.setFloatUniform("waves", g.level, g.w1, g.w2, radius);
            shader.setFloatUniform("optics", density, params.glassRefraction() * .01f,
                    params.glassDispersion() * .01f, params.glassSpecular() * .01f);
            shader.setFloatUniform("light", full ? 0f : 1f, night ? .82f : 1f);
            canvas.drawPath(liquid, paint);
            return true;
        } catch (RuntimeException | LinkageError unavailable) {
            failed = true;
            return false;
        }
    }
}
