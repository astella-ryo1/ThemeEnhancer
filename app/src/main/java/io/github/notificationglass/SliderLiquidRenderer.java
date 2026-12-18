package io.github.notificationglass;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;

final class SliderLiquidRenderer {
    private final SliderLiquidGeometry g = new SliderLiquidGeometry();
    private final SliderLiquidShader shader = new SliderLiquidShader();
    private final Path cup = new Path(), body = new Path(), surface = new Path(), rear = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix gradientMatrix = new Matrix();
    private LinearGradient gradient;
    private Path coverage;
    private int left, topOffset;
    private MaterialParams material;

    void excludeLiquid(Canvas canvas) {
        if (coverage == null) return;
        canvas.translate(left, topOffset);
        canvas.clipPath(cup);
        canvas.clipOutPath(coverage);
        canvas.translate(-left, -topOffset);
    }

    private int top, bottom, accent;
    private boolean dark;

    private void colors(ThemeBackgrounds backgrounds, boolean night) {
        MaterialParams next = MaterialParams.current();
        int color = backgrounds.accentColor();
        if (next == material && dark == night && color == accent) return;
        long pair = ThemeBackgrounds.sliderColors(night, color);
        int alpha = Math.min(255, 140 + next.glassTint() / 2 + next.solidAlpha() / 2);
        top = (alpha << 24) | next.adjustSolidRgb((int) (pair >>> 32));
        bottom = 0xff000000 | next.adjustSolidRgb((int) pair);
        gradient = new LinearGradient(0, 0, 0, 1, top, bottom, Shader.TileMode.CLAMP);
        fill.setShader(gradient);
        dark = night;
        accent = color;
        material = next;
    }

    private void curves(float cx, float cy, float radius, float dp) {
        body.rewind();
        surface.rewind();
        rear.rewind();
        for (int i = 0; i <= SliderLiquidGeometry.N; i++) {
            float u = g.span * (2f * i / SliderLiquidGeometry.N - 1);
            float v = g.level + g.wave[i];
            float x = cx + u * g.ny + v * g.nx, y = cy - u * g.nx + v * g.ny;
            float dx = Math.abs(x - cx) - cx + radius, dy = Math.abs(y - cy) - cy + radius;
            float wall = radius - Math.min(0, Math.max(dx, dy))
                    - (float) Math.hypot(Math.max(dx, 0), Math.max(dy, 0));
            float lip = 1.2f * dp * (float) Math.exp(-Math.max(0, wall) / (3 * dp));
            float shift = g.rear[i] - g.wave[i] + 2.8f * dp;
            if (i == 0) {
                body.moveTo(x, y);
                surface.moveTo(x + lip * g.nx, y + lip * g.ny);
                rear.moveTo(x + shift * g.nx, y + shift * g.ny);
            } else {
                body.lineTo(x, y);
                surface.lineTo(x + lip * g.nx, y + lip * g.ny);
                rear.lineTo(x + shift * g.nx, y + shift * g.ny);
            }
        }
        float x = cx + (g.depth + 2) * g.nx, y = cy + (g.depth + 2) * g.ny;
        body.lineTo(x + g.span * g.ny, y - g.span * g.nx);
        body.lineTo(x - g.span * g.ny, y + g.span * g.nx);
        body.close();
    }

    void draw(View view, Canvas canvas, Rect bounds, float radius, float p,
            SliderLiquidPhysics physics, ThemeBackgrounds backgrounds) {
        colors(backgrounds, backgrounds.dark(view.getResources()));
        drawInternal(view, canvas, bounds, radius, p, physics, top, bottom, material);
    }

    void drawCustom(View view, Canvas canvas, Rect bounds, float radius, float p,
            SliderLiquidPhysics physics, int topColor, int bottomColor) {
        MaterialParams next = MaterialParams.current();
        if (top != topColor || bottom != bottomColor || gradient == null) {
            top = topColor;
            bottom = bottomColor;
            gradient = new LinearGradient(0, 0, 0, 1, top, bottom, Shader.TileMode.CLAMP);
            fill.setShader(gradient);
        }
        material = next;
        drawInternal(view, canvas, bounds, radius, p, physics, topColor, bottomColor, next);
    }

    private void drawInternal(View view, Canvas canvas, Rect bounds, float radius, float p,
            SliderLiquidPhysics physics, int topColor, int bottomColor, MaterialParams mp) {
        coverage = null;
        if (p == 0) return;
        left = bounds.left;
        topOffset = bounds.top;
        float cx = bounds.width() * .5f, cy = bounds.height() * .5f;
        float dp = view.getResources().getDisplayMetrics().density;
        g.solve(bounds.width(), bounds.height(), radius, physics.angle, p, physics.q1 * dp, physics.q2 * dp);
        cup.rewind();
        cup.addRoundRect(0, 0, 2 * cx, 2 * cy, radius, radius, Path.Direction.CW);
        boolean full = p == 1;
        if (!full) curves(cx, cy, radius, dp);
        Path liquid = full ? cup : body;
        coverage = liquid;
        int save = canvas.save();
        try {
            canvas.translate(bounds.left, bounds.top);
            if (!full) canvas.clipPath(cup);
            if (shader.draw(canvas, liquid, g, cx, cy, radius, dp, topColor, bottomColor, full,
                    ThemeBackgrounds.systemNight(view.getResources()), mp)) return;
            gradientMatrix.setSinCos(-g.nx, g.ny);
            gradientMatrix.preScale(1, Math.max(1, g.depth - g.level));
            gradientMatrix.postTranslate(cx + g.level * g.nx, cy + g.level * g.ny);
            gradient.setLocalMatrix(gradientMatrix);
            canvas.drawPath(liquid, fill);
            if (full) return;
            canvas.clipPath(body);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.4f * dp);
            line.setColor(0x38ffffff);
            canvas.drawPath(rear, line);
            canvas.translate(g.nx * dp, g.ny * dp);
            line.setColor(0x34000000);
            canvas.drawPath(surface, line);
            canvas.translate(-g.nx * dp, -g.ny * dp);
            line.setStrokeWidth(1.8f * dp);
            line.setColor(0xffffffff);
            line.setAlpha(Math.min(255, mp.glassSpecular() * 3 / 2));
            canvas.drawPath(surface, line);
        } finally {
            canvas.restoreToCount(save);
        }
    }
}
