package io.github.notificationglass;

/** Conservative, single-pass separation of a mark from a flat or linear-gradient tile. */
final class IconMatte {
    static final int AUTO = 0, KEEP = 1, FORCE = 2;

    static int mode(String rules, String pkg) {
        if (pkg == null || rules == null || rules.isEmpty()) return AUTO;
        String entries = "," + rules + ",";
        if (entries.contains("," + pkg + "=1,")) return KEEP;
        return entries.contains("," + pkg + "=2,") ? FORCE : AUTO;
    }

    // Fit each channel to a plane using only the outermost solid pixels on each scanline.
    // A sharp two-colour split must fail even though almost all pixel pairs are smooth.
    private final float[] origin = new float[3], dx = new float[3], dy = new float[3];

    private boolean fit(int[] px, int w, int h) {
        int[] rim = new int[2 * (w + h)];
        int count = 0;
        for (int row = 0; row < w + h; row++) {
            int start = row < h ? row * w : row - h;
            int step = row < h ? 1 : w;
            int end = start + (row < h ? w - 1 : h - 1) * step;
            while (start < end && (px[start] >>> 24) < 235) start += step;
            while (end > start && (px[end] >>> 24) < 235) end -= step;
            if (end > start) {
                rim[count++] = start;
                rim[count++] = end;
            }
        }
        if (count < w + h) return false;
        double x = 0, y = 0, xx = 0, yy = 0, xy = 0;
        for (int i = 0; i < count; i++) {
            int u = rim[i] % w, v = rim[i] / w;
            x += u;
            y += v;
            xx += u * u;
            yy += v * v;
            xy += u * v;
        }
        x /= count;
        y /= count;
        xx -= count * x * x;
        yy -= count * y * y;
        xy -= count * x * y;
        double det = xx * yy - xy * xy;
        if (det < 1) return false;
        for (int c = 0; c < 3; c++) {
            double sum = 0, sx = 0, sy = 0;
            for (int i = 0; i < count; i++) {
                int idx = rim[i], value = (px[idx] >>> (8 * c)) & 255;
                sum += value;
                sx += value * (idx % w - x);
                sy += value * (idx / w - y);
            }
            dx[c] = (float) ((sx * yy - sy * xy) / det);
            dy[c] = (float) ((sy * xx - sx * xy) / det);
            origin[c] = (float) (sum / count - dx[c] * x - dy[c] * y);
        }
        int bad = 0;
        for (int i = 0; i < count; i++) {
            int j = rim[i];
            if (error(px[j], j % w, j / w) > 12) bad++;
        }
        return bad <= count / 25;
    }

    private int error(int pixel, int x, int y) {
        int diff = 0;
        for (int c = 0; c < 3; c++) {
            int predicted = Math.round(origin[c] + x * dx[c] + y * dy[c]);
            diff = Math.max(diff, Math.abs(((pixel >>> (8 * c)) & 255) - predicted));
        }
        return diff;
    }

    static boolean plainLayer(int[] pixels, int size) {
        IconMatte model = new IconMatte();
        if (size < 8 || pixels.length != size * size) return false;
        boolean planarRim = model.fit(pixels, size, size);
        int changed = 0, jumps = 0, radius = 0;
        int center = size / 2;
        for (int i = 0; i < pixels.length; i++) {
            int x = i % size, y = i / size, p = pixels[i];
            if ((p >>> 24) < 235) return false;
            if (model.error(p, x, y) > 14) changed++;
            if (x > 0 && distance(p, pixels[i - 1]) > 16) jumps++;
            if (y > 0 && distance(p, pixels[i - size]) > 16) jumps++;
            if (y == center && x >= center && model.error(p, x, y) > 32) radius++;
        }
        if (jumps <= 2) return true;
        if (!planarRim) return false;
        if (changed <= pixels.length / 100) return true;
        // Some adaptive layers contain a smooth centred disc against a flat outer field.
        if (radius < size * .2f || radius > size * .47f) return false;
        for (int i = 0; i < pixels.length; i++) {
            int x = i % size, y = i / size;
            double r = Math.hypot(x + .5 - size * .5, y + .5 - size * .5);
            if (r > radius + 1.5 && model.error(pixels[i], x, y) > 14) return false;
            if (r < radius - 1.5 && (model.error(pixels[i], x, y) < 24
                    || distance(pixels[i], pixels[i - 1]) > 16
                    || distance(pixels[i], pixels[i - size]) > 16)) return false;
        }
        return true;
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs((a & 255) - (b & 255)), Math.max(
                Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a >> 16 & 255) - (b >> 16 & 255))));
    }

    // Explicit force mode only. Recover a white glyph enclosed by a multicolour badge.
    static int[] enclosedGlyph(int[] pixels, int w, int h) {
        int[] out = new int[pixels.length];
        int[] queue = new int[pixels.length];
        int tail = 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int level = Math.min(p & 255, Math.min(p >> 8 & 255, p >> 16 & 255));
            if (level < 196 || (p >>> 24) < 24) continue;
            if (i % w == 0 || i % w == w - 1 || i < w || i >= pixels.length - w
                    || (pixels[i - 1] >>> 24) < 24 || (pixels[i + 1] >>> 24) < 24
                    || (pixels[i - w] >>> 24) < 24 || (pixels[i + w] >>> 24) < 24) {
                queue[tail++] = i;
            } else {
                out[i] = (p >>> 24) * (level - 196) / 59 << 24 | 0xffffff;
            }
        }
        int[] steps = {-1, 1, -w, w};
        for (int head = 0; head < tail; head++) {
            for (int step : steps) {
                int i = queue[head] + step;
                if (i < 0 || i >= pixels.length || out[i] == 0) continue;
                out[i] = 0;
                queue[tail++] = i;
            }
        }
        int ink = 0;
        for (int pixel : out) if ((pixel >>> 24) >= 24) ink++;
        return ink > pixels.length * .035f && ink < pixels.length * .42f ? out : null;
    }

    static int[] separate(int[] pixels, int w, int h) {
        if (w < 8 || h < 8 || w > 512 || h > 512 || pixels.length != w * h) return null;
        IconMatte model = new IconMatte();
        if (!model.fit(pixels, w, h)) return null;
        int left = w, top = h, right = -1, bottom = -1, solid = 0;
        int count = 0, minX = w, minY = h, maxX = -1, maxY = -1, edgeHits = 0;
        int[] out = pixels.clone();
        for (int i = 0; i < pixels.length; i++) {
            int x = i % w, y = i / w, alpha = pixels[i] >>> 24;
            if (alpha == 0) continue;
            if (alpha >= 235) {
                solid++;
                left = Math.min(left, x);
                right = Math.max(right, x);
                top = Math.min(top, y);
                bottom = Math.max(bottom, y);
            }
            int error = model.error(pixels[i], x, y);
            if (error <= 9 && (alpha >= 235 || error <= 3)) {
                out[i] = 0;
            } else if (alpha >= 24) {
                count++;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) edgeHits++;
            }
        }
        int bw = right - left + 1, bh = bottom - top + 1;
        if (solid < w * h * .24f || solid < bw * bh * .73f || bw < bh * .85f || bh < bw * .85f
                || count < solid * .035f || count > solid * .62f || edgeHits > (w + h) / 40) return null;
        // Avoid converting a ring into a featureless disc or a frame into a square.
        int fw = maxX - minX + 1, fh = maxY - minY + 1;
        if (fw >= fh * .85f && fh >= fw * .85f && count >= fw * fh * .72f) {
            int first = 0, similar = 0;
            for (int p : out) {
                if ((p >>> 24) < 24) continue;
                if (first == 0) first = p;
                if (Math.abs((p & 255) - (first & 255)) <= 24
                        && Math.abs((p >> 8 & 255) - (first >> 8 & 255)) <= 24
                        && Math.abs((p >> 16 & 255) - (first >> 16 & 255)) <= 24) similar++;
            }
            if (similar >= count * .85f) return null;
        }
        return out;
    }
}
