package io.github.notificationglass;

final class SliderLiquidPhysics {
    private float target, velocity, v1, v2;
    private int quiet;
    private long last;
    float angle, q1, q2, progress = -1f;
    boolean awake;

    private static float wrap(float x) {
        return (float) Math.atan2(Math.sin(x), Math.cos(x));
    }

    private static float limit(float x, float max) {
        return Math.max(-max, Math.min(max, x));
    }

    void reset() {
        angle = target = velocity = q1 = q2 = v1 = v2 = 0;
        progress = -1;
        awake = false;
        last = 0;
    }

    private void wake() {
        quiet = 0;
        awake = true;
    }

    void tilt(float radians, float shake) {
        float delta = wrap(radians - target);
        if (Math.abs(delta) < .003f && Math.abs(shake) < .04f) return;
        target = radians;
        v1 = limit(v1 + limit(delta * 40 + shake * 6, 30), 90);
        v2 = limit(v2 - delta * 12, 60);
        wake();
    }

    void fill(float p) {
        if (progress == p) return;
        if (progress >= 0) {
            float dp = p - progress;
            v1 = limit(v1 + dp * 100, 90);
            v2 = limit(v2 + dp * 310, 70);
            wake();
        }
        progress = p;
        if (p == 0 || p == 1) q1 = q2 = v1 = v2 = 0;
    }

    void step(long now, float density) {
        if (!awake) return;
        float dt = last == 0 ? 1f / 120 : Math.min(.05f, Math.max(0, (now - last) * 1e-9f));
        last = now;
        int steps = Math.max(1, (int) Math.ceil(dt * 120));
        dt /= steps;
        for (int i = 0; i < steps; i++) {
            velocity += (355 * wrap(target - angle) - 27 * velocity) * dt;
            angle = wrap(angle + velocity * dt);
            v1 -= (227 * q1 + 12.7f * v1) * dt;
            v2 -= (835 * q2 + 33.5f * v2) * dt;
            q1 = limit(q1 + v1 * dt, 3.5f);
            q2 = limit(q2 + v2 * dt, 1.5f);
        }
        if (Math.abs(wrap(target - angle)) < .0026f && Math.abs(velocity) < .0087f
                && (Math.abs(q1) + Math.abs(q2)) * density < .15f
                && (Math.abs(v1) + Math.abs(v2)) * density < 1) {
            if (++quiet >= 6) {
                angle = target;
                velocity = q1 = q2 = v1 = v2 = 0;
                awake = false;
                last = 0;
            }
        } else {
            quiet = 0;
        }
    }
}
