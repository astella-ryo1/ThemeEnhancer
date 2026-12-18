package io.github.notificationglass;

final class SliderLiquidGeometry {
    static final int N = 64;
    private static final int ARC = 24, COUNT = 4 * (ARC + 1);
    private final double[] x = new double[COUNT], y = new double[COUNT];
    private final double[] u = new double[COUNT + 2 * N + 1], v = new double[u.length];
    private final double[] z = new double[u.length];
    private final float[] mode = new float[N + 1];
    final float[] wave = new float[N + 1], rear = new float[N + 1];
    private int count;
    private double total;
    private float a, b, radius, cachedAngle = Float.NaN;
    float nx, ny, span, depth, level, w1, w2;

    SliderLiquidGeometry() {
        for (int i = 0; i <= N; i++) mode[i] = (float) Math.cos(i * Math.PI / N);
    }

    private void outline(float halfWidth, float halfHeight, float r) {
        a = halfWidth;
        b = halfHeight;
        radius = r;
        cachedAngle = Float.NaN;
        int k = 0;
        for (int j = 0; j < 4; j++) {
            double cx = j == 0 || j == 3 ? a - r : r - a;
            double cy = j < 2 ? b - r : r - b;
            for (int i = 0; i <= ARC; i++) {
                double phi = (j + i / (double) ARC) * Math.PI * .5;
                x[k] = cx + r * Math.cos(phi);
                y[k++] = cy + r * Math.sin(phi);
            }
        }
        total = 0;
        for (int i = 0, j = COUNT - 1; i < COUNT; j = i++) {
            total += .5 * (x[j] * y[i] - x[i] * y[j]);
        }
    }

    private void project(float angle) {
        nx = (float) Math.sin(angle);
        ny = (float) Math.cos(angle);
        span = (a - radius) * Math.abs(ny) + (b - radius) * Math.abs(nx) + radius;
        depth = (a - radius) * Math.abs(nx) + (b - radius) * Math.abs(ny) + radius;
        count = 0;
        // Split each edge at wave knots. A convex outline crosses each knot at most twice.
        for (int i = 0; i <= COUNT; i++) {
            int j = i % COUNT;
            double end = Math.max(0, Math.min(N, (x[j] * ny - y[j] * nx + span) * N / (2 * span)));
            double bottom = x[j] * nx + y[j] * ny;
            if (i > 0) {
                double start = u[count - 1], top = v[count - 1];
                int step = end > start ? 1 : -1;
                int k = step > 0 ? (int) start + 1 : (int) Math.ceil(start) - 1;
                for (; (end - k) * step > 0; k += step) {
                    u[count] = k;
                    v[count++] = top + (bottom - top) * (k - start) / (end - start);
                }
            }
            u[count] = end;
            v[count++] = bottom;
        }
        cachedAngle = angle;
    }

    // Green's theorem: -integral max(v - wave(u) - h, 0) du along the boundary.
    double area(double h) {
        double sum = 0, left = z[0] - h;
        for (int i = 1; i < count; i++) {
            double right = z[i] - h;
            double twice = left >= 0
                    ? (right >= 0 ? left + right : left * left / (left - right))
                    : (right > 0 ? right * right / (right - left) : 0);
            sum += (u[i - 1] - u[i]) * twice;
            left = right;
        }
        return sum * span / N;
    }

    void solve(float width, float height, float r, float angle, float p, float first, float second) {
        if (a != width / 2 || b != height / 2 || radius != r) outline(width / 2, height / 2, r);
        if (angle != cachedAngle) project(angle);
        float gain = 4 * p * (1 - p);
        w1 = first * gain;
        w2 = second * gain;
        for (int i = 0; i <= N; i++) {
            float t = mode[i], s = 2 * t * t - 1;
            wave[i] = w1 * t + w2 * s;
            rear[i] = -.48f * w1 * t + .8f * w2 * s;
        }
        for (int i = 0; i < count; i++) {
            int k = Math.min(N - 1, (int) u[i]);
            z[i] = v[i] - wave[k] - (u[i] - k) * (wave[k + 1] - wave[k]);
        }
        if (p <= 0 || p >= 1) {
            level = p <= 0 ? depth : -depth;
            return;
        }
        double hi = depth + Math.abs(w1) + Math.abs(w2), lo = -hi;
        for (int i = 0; i < 16; i++) {
            double mid = (hi + lo) * .5;
            if (area(mid) > p * total) lo = mid;
            else hi = mid;
        }
        level = (float) ((lo + hi) * .5);
    }
}
