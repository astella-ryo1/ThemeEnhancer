package io.github.notificationglass;

/** Conservative, single-pass separation of a mark from a flat or linear-gradient tile. */
final class IconMatte {
    static final int AUTO = 0, KEEP = 1, FORCE = 2;

    static int activeEffects(int effects, int gloss, int gradient) {
        return effects & ((gloss > 0 ? 1 : 0) | (gradient > 0 ? 2 : 0));
    }

    static float fillRatio(int radius, float scale) {
        // 54% (default, radius=0) to 76% (radius=25) at scale=1.0; max 0.76 * 1.3 = 0.988 <= 1.0.
        return Math.min(1f, (0.54f + radius * 0.0088f) * scale);
    }

    static int mode(String rules, String pkg) {
        String val = ruleValue(rules, pkg);
        if (val == null || val.isEmpty()) return AUTO;
        char c = val.charAt(0);
        if (c == '1') return KEEP;
        if (c == '2') return FORCE;
        return AUTO;
    }

    static int effectMask(String rules, String pkg, int fallback) {
        String val = ruleValue(rules, pkg);
        if (val != null && val.length() >= 3 && val.charAt(1) == '.') {
            int fx = val.charAt(2) - '0';
            if (fx >= 0 && fx <= 3) return fx;
        }
        return fallback;
    }

    static boolean hasExplicitEffect(String rules, String pkg) {
        String val = ruleValue(rules, pkg);
        return val != null && val.length() >= 3 && val.charAt(1) == '.';
    }

    private static String ruleValue(String rules, String pkg) {
        if (pkg == null || pkg.isEmpty() || rules == null || rules.isEmpty()) return null;
        String token = "," + pkg + "=";
        String wrapped = "," + rules + ",";
        int idx = wrapped.indexOf(token);
        if (idx < 0) return null;
        int start = idx + token.length();
        int end = wrapped.indexOf(',', start);
        return end > start ? wrapped.substring(start, end) : null;
    }

    // Fit each channel to a plane (or 2nd-order smooth surface for radial/vignette gradients)
    // using only the outermost solid pixels on each scanline.
    // A sharp two-colour split must fail even though almost all pixel pairs are smooth.
    private final float[] origin = new float[3], dx = new float[3], dy = new float[3];
    private final float[][] quad = new float[3][6];
    private boolean useQuad;

    private boolean fitQuad(int[] px, int w, int h) {
        if (px == null || w < 2 || h < 2 || (long) w * h > px.length) return false;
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
        double[][] a = new double[6][6];
        double[][] b = new double[3][6];
        double invW = 2d / Math.max(1, w - 1), invH = 2d / Math.max(1, h - 1);
        double[] ft = new double[6];
        for (int i = 0; i < count; i++) {
            int idx = rim[i];
            double nu = (idx % w) * invW - 1d;
            double nv = (idx / w) * invH - 1d;
            ft[0] = 1d;
            ft[1] = nu;
            ft[2] = nv;
            ft[3] = nu * nu;
            ft[4] = nu * nv;
            ft[5] = nv * nv;
            for (int r = 0; r < 6; r++) {
                for (int k = 0; k < 6; k++) a[r][k] += ft[r] * ft[k];
                for (int c = 0; c < 3; c++) b[c][r] += ft[r] * ((px[idx] >>> (8 * c)) & 255);
            }
        }
        for (int c = 0; c < 3; c++) {
            double[] sol = solve6(a, b[c]);
            if (sol == null) return false;
            for (int k = 0; k < 6; k++) {
                float v = (float) sol[k];
                if (!Double.isFinite(sol[k]) || !Float.isFinite(v)) return false;
                quad[c][k] = v;
            }
        }
        useQuad = true;
        int bad = 0;
        for (int i = 0; i < count; i++) {
            int j = rim[i];
            if (errorQuad(px[j], j % w, j / w, w, h) > 12) bad++;
        }
        if (bad <= count / 16) return true;
        useQuad = false;
        return false;
    }

    private static double[] solve6(double[][] a, double[] b) {
        double[][] m = new double[6][7];
        for (int i = 0; i < 6; i++) {
            System.arraycopy(a[i], 0, m[i], 0, 6);
            m[i][6] = b[i];
        }
        for (int i = 0; i < 6; i++) {
            int piv = i;
            for (int r = i + 1; r < 6; r++) {
                if (Math.abs(m[r][i]) > Math.abs(m[piv][i])) piv = r;
            }
            if (!(Math.abs(m[piv][i]) >= 1e-9) || !Double.isFinite(m[piv][i])) return null;
            double[] tmp = m[i];
            m[i] = m[piv];
            m[piv] = tmp;
            double div = m[i][i];
            for (int j = i; j < 7; j++) m[i][j] /= div;
            for (int r = 0; r < 6; r++) {
                if (r == i) continue;
                double f = m[r][i];
                for (int j = i; j < 7; j++) m[r][j] -= f * m[i][j];
            }
        }
        double[] sol = new double[6];
        for (int i = 0; i < 6; i++) {
            if (!Double.isFinite(m[i][6])) return null;
            sol[i] = m[i][6];
        }
        return sol;
    }

    private int errorQuad(int pixel, int x, int y, int w, int h) {
        float nu = x * (2f / Math.max(1, w - 1)) - 1f;
        float nv = y * (2f / Math.max(1, h - 1)) - 1f;
        float nu2 = nu * nu, nuv = nu * nv, nv2 = nv * nv;
        int diff = 0;
        for (int c = 0; c < 3; c++) {
            float[] q = quad[c];
            int predicted = Math.round(q[0] + q[1] * nu + q[2] * nv + q[3] * nu2 + q[4] * nuv + q[5] * nv2);
            diff = Math.max(diff, Math.abs(((pixel >>> (8 * c)) & 255) - predicted));
        }
        return diff;
    }

    private boolean fit(int[] px, int w, int h) {
        if (px == null || w < 2 || h < 2 || (long) w * h > px.length) return false;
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
            xx += (double) u * u;
            yy += (double) v * v;
            xy += (double) u * v;
        }
        x /= count;
        y /= count;
        xx -= count * x * x;
        yy -= count * y * y;
        xy -= count * x * y;
        double det = xx * yy - xy * xy;
        if (!(det >= 1) || !Double.isFinite(det)) return false;
        float[] nextOrigin = new float[3], nextDx = new float[3], nextDy = new float[3];
        for (int c = 0; c < 3; c++) {
            double sum = 0, sx = 0, sy = 0;
            for (int i = 0; i < count; i++) {
                int idx = rim[i], value = (px[idx] >>> (8 * c)) & 255;
                sum += value;
                sx += value * (idx % w - x);
                sy += value * (idx / w - y);
            }
            double dxc = (sx * yy - sy * xy) / det;
            double dyc = (sy * xx - sx * xy) / det;
            double oc = sum / count - dxc * x - dyc * y;
            if (!Double.isFinite(dxc) || !Double.isFinite(dyc) || !Double.isFinite(oc)) return false;
            nextDx[c] = (float) dxc;
            nextDy[c] = (float) dyc;
            nextOrigin[c] = (float) oc;
            if (!Float.isFinite(nextDx[c]) || !Float.isFinite(nextDy[c]) || !Float.isFinite(nextOrigin[c])) return false;
        }
        System.arraycopy(nextOrigin, 0, origin, 0, 3);
        System.arraycopy(nextDx, 0, dx, 0, 3);
        System.arraycopy(nextDy, 0, dy, 0, 3);
        int bad = 0;
        for (int i = 0; i < count; i++) {
            int j = rim[i];
            if (error(px[j], j % w, j / w) > 12) bad++;
        }
        return bad <= count / 25;
    }

    // A logo may touch the tile boundary. Require the same flat colour on
    // every side before allowing ink at the edge (never infer it from a corner).
    private boolean flatSides(int[] pixels, int w, int h) {
        if (pixels == null || w < 2 || h < 2 || (long) w * h > pixels.length) return false;
        int candidate = 0, votes = 0;
        for (int i = 0; i < 2 * (w + h); i++) {
            int p = pixels[edgeIndex(i, w, h)];
            if ((p >>> 24) < 235) continue;
            if (votes == 0) candidate = p;
            votes += distance(candidate, p) <= 4 ? 1 : -1;
        }
        if (votes <= 0) return false;
        int offset = 0, weakSides = 0, strong90 = 0, mid60 = 0;
        float minRatio = 1f;
        for (int side = 0; side < 4; side++) {
            int length = side < 2 ? w : h;
            int matches = 0, solid = 0;
            for (int i = 0; i < length; i++) {
                int p = pixels[edgeIndex(offset++, w, h)];
                if ((p >>> 24) < 235) continue;
                solid++;
                if (distance(candidate, p) <= 4) matches++;
            }
            if (solid < length / 2) return false;
            float ratio = matches / (float) solid;
            if (ratio < minRatio) minRatio = ratio;
            if (ratio < .74f) weakSides++;
            if (ratio >= .90f) strong90++;
            if (ratio >= .60f) mid60++;
        }
        boolean standardFlat = minRatio >= .42f && weakSides <= 1;
        boolean oneTouchedSideFlat = strong90 >= 2 && mid60 >= 3 && minRatio >= .20f;
        if (!standardFlat && !oneTouchedSideFlat) return false;
        for (int c = 0; c < 3; c++) {
            origin[c] = (candidate >>> (8 * c)) & 255;
            dx[c] = dy[c] = 0;
        }
        return true;
    }

    private static int edgeIndex(int i, int w, int h) {
        int pad = Math.min(w, h) / 32;
        if (i < w) return pad * w + i;
        if (i < 2 * w) return (h - 1 - pad) * w + i - w;
        i -= 2 * w;
        return i < h ? i * w + pad : (i - h) * w + w - 1 - pad;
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
        if (pixels == null || size < 8 || (long) size * size != pixels.length) return false;
        IconMatte model = new IconMatte();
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
                    || (x > 0 && distance(pixels[i], pixels[i - 1]) > 16)
                    || (y > 0 && distance(pixels[i], pixels[i - size]) > 16))) return false;
        }
        return true;
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs((a & 255) - (b & 255)), Math.max(
                Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a >> 16 & 255) - (b >> 16 & 255))));
    }

    // Explicit force mode only. Recover a white glyph enclosed by a multicolour badge.
    static int[] enclosedGlyph(int[] pixels, int w, int h) {
        if (pixels == null || w <= 0 || h <= 0 || (long) w * h != pixels.length) return null;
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
        if (pixels == null || w < 8 || h < 8 || w > 512 || h > 512 || (long) w * h != pixels.length) return null;
        IconMatte model = new IconMatte();
        if (model.flatSides(pixels, w, h)) return model.extract(pixels, w, h, true);
        if (model.fit(pixels, w, h)) {
            int[] out = model.extract(pixels, w, h, false);
            if (out != null) return out;
        }
        return model.fitQuad(pixels, w, h) ? model.extract(pixels, w, h, false) : null;
    }

    private int[] extract(int[] pixels, int w, int h, boolean flat) {
        if (pixels == null || w <= 0 || h <= 0 || (long) w * h != pixels.length) return null;
        int left = w, top = h, right = -1, bottom = -1, solid = 0;
        int count = 0, minX = w, minY = h, maxX = -1, maxY = -1, edgeHits = 0;
        int bgTol = useQuad ? 12 : 9;
        int aaTol = useQuad ? 6 : 3;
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
            int error = useQuad ? errorQuad(pixels[i], x, y, w, h) : error(pixels[i], x, y);
            if (error <= bgTol && (alpha >= 235 || error <= aaTol)) {
                out[i] = 0;
            } else if (alpha >= 24) {
                count++;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                if (alpha >= 235 && (x == 0 || y == 0 || x == w - 1 || y == h - 1)) edgeHits++;
            }
        }
        if (solid == 0) return null;
        int bw = right - left + 1, bh = bottom - top + 1;
        if (solid < (long) w * h * .24f || solid < (long) bw * bh * .73f || bw < bh * .85f || bh < bw * .85f
                || count < solid * .035f || count > solid * .62f
                || (!flat && edgeHits > (w + h) / 16)) return null;
        // Avoid converting a ring into a featureless disc or a frame into a square.
        int fw = maxX - minX + 1, fh = maxY - minY + 1;
        if (fw >= fh * .85f && fh >= fw * .85f && count >= (long) fw * fh * .72f) {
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

    // Vertical stops sampled from the adapted folder, compass and notes icons.
    static int[] themePalette() {
        // Top, body, secondary structure, fine detail, small accent.
        return new int[]{0xfff9dffb, 0xfffafbfe, 0xffffcbf6, 0xff925fc5, 0xffffe9ce};
    }

    static int[] glassPalette() {
        return new int[]{0xffe0e5ff, 0xfffbfdff, 0xffcdd7ff, 0xff8568bf, 0xffffe6da};
    }

    // Only the coloured layers inherit the tile hue. Keep the white body neutral.
    static int[] accentPalette(int accent) {
        if (accent < 0) return themePalette();
        int tint = accent & 0xffffff;
        // A pastel tile still needs a legible secondary mark on white.
        float pale = clamp01((luma(tint) - 165) / 75f);
        int shadow = blend(tint, 0x39334f, .25f + .32f * pale);
        int surface = blend(tint, 0xffffff, .28f);
        int secondary = blend(surface, shadow, .08f + .24f * pale);
        return new int[]{0xff000000 | blend(surface, 0xffffff, .76f), 0xfffcfcfe,
                0xff000000 | secondary, 0xff000000 | shadow,
                0xff000000 | blend(surface, 0xffffff, .50f)};
    }

    static int[] shiftPaletteHue(int[] palette, int hueShiftDeg) {
        if (palette == null) return null;
        int deg = ((hueShiftDeg % 360) + 360) % 360;
        if (deg == 0) return palette;
        float shift = deg / 360f;
        int[] out = new int[palette.length];
        for (int i = 0; i < palette.length; i++) {
            int p = palette[i];
            int a = p & 0xff000000;
            float r = ((p >>> 16) & 255) / 255f;
            float g = ((p >>> 8) & 255) / 255f;
            float b = (p & 255) / 255f;
            float max = Math.max(r, Math.max(g, b));
            float min = Math.min(r, Math.min(g, b));
            float l = (max + min) * 0.5f;
            float d = max - min;
            if (d <= 1e-6f) {
                out[i] = p;
                continue;
            }
            float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            float h;
            if (max == r) {
                h = ((g - b) / d + (g < b ? 6f : 0f)) / 6f;
            } else if (max == g) {
                h = ((b - r) / d + 2f) / 6f;
            } else {
                h = ((r - g) / d + 4f) / 6f;
            }
            float nh = h + shift;
            if (nh >= 1f) nh -= 1f;
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s;
            float p2 = 2f * l - q;
            int outR = clampByte(Math.round(hueToRgb(p2, q, nh + 1f / 3f) * 255f));
            int outG = clampByte(Math.round(hueToRgb(p2, q, nh) * 255f));
            int outB = clampByte(Math.round(hueToRgb(p2, q, nh - 1f / 3f) * 255f));
            out[i] = a | (outR << 16) | (outG << 8) | outB;
        }
        return out;
    }

    static void applyThemeGradient(int[] px, int w, int h, int[] palette, boolean glass) {
        applyThemeGradient(px, w, h, palette, glass, 100, 0);
    }

    static void applyThemeGradient(int[] px, int w, int h, int[] palette, boolean glass,
            int strengthPct, int hueShiftDeg) {
        if (px == null || w <= 0 || h <= 0 || palette == null || palette.length < 5) return;
        int clampedStrength = Math.max(0, Math.min(150, strengthPct));
        if (clampedStrength == 0) return;
        long total = (long) w * h;
        int len = total > px.length ? px.length : (int) total;
        if (len <= 0) return;
        int[] activePalette = hueShiftDeg != 0 ? shiftPaletteHue(palette, hueShiftDeg) : palette;
        if (activePalette == null || activePalette.length < 5) return;
        int top = h, bottom = -1, left = w, right = -1, count = 0;
        // Find the dominant foreground colour independently of its brightness.
        // A dark glyph and a white glyph should both get a white body.
        int[] bins = new int[512];
        int peak = 0, dominant = 0;
        for (int i = 0; i < len; i++) {
            int p = px[i];
            if ((p >>> 24) < 128) continue;
            top = Math.min(top, i / w);
            bottom = i / w;
            left = Math.min(left, i % w);
            right = Math.max(right, i % w);
            int bin = ((p >> 15) & 448) | ((p >> 10) & 56) | ((p >> 5) & 7);
            if (++bins[bin] > peak) {
                peak = bins[bin];
                dominant = p;
            }
            count++;
        }
        if (count == 0) return;
        int[] histogram = new int[256];
        for (int i = 0; i < len; i++) {
            int p = px[i];
            if ((p >>> 24) >= 128) histogram[structureDistance(p, dominant)]++;
        }
        // Reserve stronger tones for minority shapes, even on complex artwork.
        int pivot = 0;
        for (int n = 0; pivot < 255 && (n += histogram[pivot]) < count * .55f; pivot++) {}
        float start = Math.max(12f, pivot * .82f);
        int upper = 255;
        for (int n = 0; upper > 0 && (n += histogram[upper]) <= count / 40; upper--) {}
        float range = Math.max(55f, Math.min(165f, upper - start));
        float mixRatio = Math.min(1f, clampedStrength / 100f);
        float boost = Math.max(0f, (clampedStrength - 100) / 50f);
        float invWidth = 1f / Math.max(1, right - left);
        float invHeight = 1f / Math.max(1, bottom - top);
        for (int i = 0; i < len; ) {
            int y = i / w;
            int rowEnd = i + Math.min(w, len - i);
            float pos = clamp01((y - top) * invHeight);
            float wash = clamp01(1f - pos / (glass ? .50f : .55f));
            int base = blend(activePalette[1], activePalette[0], wash);
            for (; i < rowEnd; i++) {
                int p = px[i];
                if ((p >>> 24) == 0) continue;
                float x = clamp01((i % w - left) * invWidth);
                float tone = clamp01((structureDistance(p, dominant) - start) / range);
                tone *= 1.55f - .55f * tone;
                int detail = blend(activePalette[2], activePalette[3],
                        (.28f + .22f * pos + .15f * boost) * tone);
                if (tone > .5f && (p >> 16 & 255) - (p & 255) > 55) {
                    detail = blend(detail, activePalette[4], .52f);
                }
                int color = blend(base, detail, tone);
                if (boost > 0f) color = blend(color, activePalette[0], boost * .20f * wash);
                if (glass) {
                    float sheen = clamp01(1f - Math.abs(pos + .42f * x - .52f) * 4.6f);
                    color = blend(color, activePalette[2], clamp01(pos + .25f * x - .82f) * .30f);
                    color = blend(color, 0xffffff, sheen * (.42f - .32f * tone));
                }
                if (mixRatio < 0.999f) {
                    color = blend(p & 0x00ffffff, color, mixRatio);
                }
                px[i] = (p & 0xff000000) | color;
            }
        }
    }

    private static int structureDistance(int p, int body) {
        int dr = Math.abs((p >> 16 & 255) - (body >> 16 & 255));
        int dg = Math.abs((p >> 8 & 255) - (body >> 8 & 255));
        int db = Math.abs((p & 255) - (body & 255));
        return (Math.abs(luma(p) - luma(body)) + Math.max(dr, Math.max(dg, db))) / 2;
    }

    private static int luma(int p) {
        return (54 * (p >>> 16 & 255) + 183 * (p >>> 8 & 255) + 19 * (p & 255) + 128) >>> 8;
    }

    private static int blend(int from, int to, float t) {
        int color = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >>> shift & 255, b = to >>> shift & 255;
            color |= Math.round(a + (b - a) * t) << shift;
        }
        return color;
    }

    // Hue-preserving glossy crystal (G1): keeps rich brand hue intact while adding
    // an upper curved glass specular dome, top-left white rim bevel, and lower depth.
    static void applyFrostedMist(int[] px, int w, int h) {
        applyGlossInternal(px, w, h, true, 100);
    }

    static void applyFrostedMist(int[] px, int w, int h, int glossPct) {
        applyGlossInternal(px, w, h, true, glossPct);
    }

    // Gloss-only overlay (used when combined with theme gradient so gradient palette stays intact).
    static void applyGlossOverlay(int[] px, int w, int h) {
        applyGlossInternal(px, w, h, false, 100);
    }

    static void applyGlossOverlay(int[] px, int w, int h, int glossPct) {
        applyGlossInternal(px, w, h, false, glossPct);
    }

    private static void applyGlossInternal(int[] px, int w, int h, boolean adjustHsl, int glossPct) {
        if (px == null || w <= 0 || h <= 0) return;
        int clampedGloss = Math.max(0, Math.min(150, glossPct));
        if (clampedGloss == 0) return;
        long total = (long) w * h;
        int len = total > px.length ? px.length : (int) total;
        if (len <= 0) return;
        float gScale = clampedGloss / 100f;
        float hslBlend = Math.min(1f, gScale);
        int top = h, bottom = -1, left = w, right = -1;
        int[] alpha = new int[len];
        for (int i = 0; i < len; i++) {
            int a = px[i] >>> 24;
            alpha[i] = a;
            if (a < 96) continue;
            int y = i / w, x = i % w;
            if (y < top) top = y;
            if (y > bottom) bottom = y;
            if (x < left) left = x;
            if (x > right) right = x;
        }
        if (bottom < top) {
            top = 0; bottom = h - 1; left = 0; right = w - 1;
        }
        int bw = Math.max(1, right - left);
        int bh = Math.max(1, bottom - top);
        boolean useRim = bw >= 6 && bh >= 6;
        int rimStep = Math.max(1, Math.round(Math.min(bw, bh) / 56f));
        for (int i = 0; i < len; i++) {
            int p = px[i];
            int a = alpha[i];
            if (a == 0) continue;
            int y = i / w, x = i % w;
            float ny = clamp01((y - top) / (float) bh);
            float nx = clamp01((x - left) / (float) bw);
            float rimTl = 0f;
            if (useRim) {
                int tlX = x - rimStep, tlY = y - rimStep;
                int tlA = (tlX >= 0 && tlY >= 0) ? alpha[tlY * w + tlX] : 0;
                rimTl = Math.max(0f, (a - tlA) / 255f);
            }
            float origR = ((p >>> 16) & 255) / 255f;
            float origG = ((p >>> 8) & 255) / 255f;
            float origB = (p & 255) / 255f;
            float nr = origR, ng = origG, nb = origB;
            if (adjustHsl) {
                float max = Math.max(nr, Math.max(ng, nb));
                float min = Math.min(nr, Math.min(ng, nb));
                float l = (max + min) * 0.5f;
                float hue = 0f, s = 0f;
                float d = max - min;
                if (d > 1e-6f) {
                    s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
                    if (max == nr) {
                        hue = ((ng - nb) / d + (ng < nb ? 6f : 0f)) / 6f;
                    } else if (max == ng) {
                        hue = ((nb - nr) / d + 2f) / 6f;
                    } else {
                        hue = ((nr - ng) / d + 4f) / 6f;
                    }
                }
                float ns = Math.min(0.88f, s * 0.90f);
                float nl = l > 0.88f ? 0.88f + (l - 0.88f) * 0.92f : 0.18f + l * 0.72f;
                if (ns <= 1e-6f) {
                    nr = ng = nb = nl;
                } else {
                    float q = nl < 0.5f ? nl * (1f + ns) : nl + ns - nl * ns;
                    float p2 = 2f * nl - q;
                    nr = hueToRgb(p2, q, hue + 1f / 3f);
                    ng = hueToRgb(p2, q, hue);
                    nb = hueToRgb(p2, q, hue - 1f / 3f);
                }
                if (hslBlend < 0.999f) {
                    nr = origR + (nr - origR) * hslBlend;
                    ng = origG + (ng - origG) * hslBlend;
                    nb = origB + (nb - origB) * hslBlend;
                }
            }
            float dx = nx - 0.35f;
            float arc = clamp01((0.48f - ny - 0.14f * dx * dx) / 0.10f);
            float arcGrad = arc * (0.28f + 0.45f * clamp01(1f - ny * 1.8f)) * gScale;
            float bot = clamp01((ny - 0.48f) * 1.4f);
            // The pastel gradient already supplies depth. Avoid a second grey shadow.
            float shadeScale = 1f - Math.min(0.42f, (adjustHsl ? .25f : .028f) * gScale) * bot;
            if (!adjustHsl) arcGrad *= .25f + .42f * clamp01((.95f - ng) * 3f);
            float hl = Math.min(0.95f, arcGrad + 0.80f * gScale * rimTl);
            int outR = clampByte(Math.round(nr * 255f * shadeScale * (1f - hl) + 255f * hl));
            int outG = clampByte(Math.round(ng * 255f * shadeScale * (1f - hl) + 255f * hl));
            int outB = clampByte(Math.round(nb * 255f * shadeScale * (1f - hl) + 255f * hl));
            px[i] = (a << 24) | (outR << 16) | (outG << 8) | outB;
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(1f, v);
    }

    private static float hueToRgb(float p, float q, float t) {
        if (t < 0f) t += 1f;
        if (t > 1f) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 0.5f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    private static int clampByte(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }
}
