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

    // Fit each channel to a plane (or 2nd-order smooth surface for radial/vignette gradients)
    // using only the outermost solid pixels on each scanline.
    // A sharp two-colour split must fail even though almost all pixel pairs are smooth.
    private final float[] origin = new float[3], dx = new float[3], dy = new float[3];
    private final float[][] quad = new float[3][6];
    private boolean useQuad;

    private boolean fitQuad(int[] px, int w, int h) {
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
            for (int k = 0; k < 6; k++) quad[c][k] = (float) sol[k];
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
            if (Math.abs(m[piv][i]) < 1e-9) return null;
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
        for (int i = 0; i < 6; i++) sol[i] = m[i][6];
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

    // A logo may touch the tile boundary. Require the same flat colour on
    // every side before allowing ink at the edge (never infer it from a corner).
    private boolean flatSides(int[] pixels, int w, int h) {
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
        if (model.flatSides(pixels, w, h)) return model.extract(pixels, w, h, true);
        if (model.fit(pixels, w, h)) {
            int[] out = model.extract(pixels, w, h, false);
            if (out != null) return out;
        }
        return model.fitQuad(pixels, w, h) ? model.extract(pixels, w, h, false) : null;
    }

    private int[] extract(int[] pixels, int w, int h, boolean flat) {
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
        int bw = right - left + 1, bh = bottom - top + 1;
        if (solid < w * h * .24f || solid < bw * bh * .73f || bw < bh * .85f || bh < bw * .85f
                || count < solid * .035f || count > solid * .62f
                || (!flat && edgeHits > (w + h) / 16)) return null;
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

    // Vertical stops sampled from the adapted folder, compass and notes icons.
    static int[] themePalette() {
        return new int[]{0xfffdddff, 0xfff7f9fc, 0xfffbcaff, 0xffad80da};
    }

    static void applyThemeGradient(int[] px, int w, int h, int[] palette, boolean glass) {
        int top = h, bottom = -1, left = w, right = -1, count = 0;
        int[] hist = new int[256];
        for (int i = 0; i < px.length; i++) {
            if ((px[i] >>> 24) < 128) continue;
            top = Math.min(top, i / w);
            bottom = i / w;
            left = Math.min(left, i % w);
            right = Math.max(right, i % w);
            hist[luma(px[i])]++;
            count++;
        }
        if (count == 0) return;
        // Keep narrow highlights but ignore isolated resampling noise.
        int lo = 0, hi = 255, trim = count / 50;
        for (int n = 0; lo < 255 && (n += hist[lo]) <= trim; lo++) {}
        for (int n = 0; hi > 0 && (n += hist[hi]) <= trim; hi--) {}
        float strength = Math.min(1f, Math.max(0f, (hi - lo - 18) / 105f));
        float invWidth = 1f / Math.max(1, right - left);
        for (int y = 0; y < h; y++) {
            float pos = Math.max(0f, Math.min(1f, (y - top) / (float) Math.max(1, bottom - top)));
            int base = blend(palette[0], palette[1], Math.min(1f, pos * 2.1f));
            int detail = blend(palette[2], palette[3], pos);
            for (int i = y * w; i < (y + 1) * w; i++) {
                int p = px[i];
                if ((p >>> 24) == 0) continue;
                float tone = Math.max(0f, Math.min(1f, (luma(p) - lo) / (float) Math.max(1, hi - lo)));
                int color = blend(base, detail, strength * tone);
                if (glass) {
                    // Match the glass tile's upper-left reflection without applying
                    // its translucent shell to thin lettering or the inner mark.
                    float x = Math.max(0f, Math.min(1f, (i % w - left) * invWidth));
                    float light = Math.max(0f, 1f - Math.abs(pos + .45f * x - .45f) * 4f);
                    float shade = Math.max(0f, pos + .25f * x - .55f);
                    color = blend(color, palette[3], shade * .32f);
                    color = blend(color, 0xecf6ff, .12f);
                    color = blend(color, 0xffffff, light * (.65f - .35f * strength * tone));
                }
                px[i] = (p & 0xff000000) | color;
            }
        }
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
}
