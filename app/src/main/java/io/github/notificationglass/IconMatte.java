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

    // Only accept full-bleed paintings. A flat square or a padded logo keeps its own mask.
    static boolean fullArtwork(int[] px, int w, int h) {
        if (px == null || w < 32 || h < 32 || (long) w * h != px.length
                || Math.min(w, h) < .9f * Math.max(w, h)) return false;
        int band = Math.min(w, h) / 7, edge = 0, jumps = 0, colors = 0;
        boolean[] seen = new boolean[4096];
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            if ((p >>> 24) < 224) return false;
            int x = i % w, y = i / w;
            if (x >= band && x < w - band && y >= band && y < h - band) continue;
            int key = (p >> 12 & 3840) | (p >> 8 & 240) | (p >> 4 & 15);
            if (!seen[key]) {
                seen[key] = true;
                colors++;
            }
            edge++;
            if ((x > 0 && distance(p, px[i - 1]) > 12)
                    || (y > 0 && distance(p, px[i - w]) > 12)) jumps++;
        }
        return colors >= 40 && jumps >= edge * .035f;
    }

    // Round the painting itself before fitting it. Keep the centre and lower badges opaque.
    static void softenArtwork(int[] px, int w, int h) {
        float size = Math.min(w, h), radius = size * .28f;
        for (int y = 0; y < h; y++) {
            float dy = radius - Math.min(y + .5f, h - y - .5f);
            for (int x = 0; x < w; x++) {
                float dx = radius - Math.min(x + .5f, w - x - .5f);
                float inset = radius - (dx > 0 && dy > 0
                        ? (float) Math.sqrt(dx * dx + dy * dy) : Math.max(dx, dy));
                if (inset >= size * .115f) continue;
                int i = y * w + x, p = px[i];
                float f = clamp01(inset / (size * .115f));
                float coverage = f * f * (3f - 2f * f);
                float rim = clamp01(1f - inset / (size * .115f));
                px[i] = Math.round((p >>> 24) * coverage) << 24
                        | blend(p, 0xffffff, .65f * rim * rim);
            }
        }
    }

    // Match the full cloud-game painting independently of the package and seasonal replacements.
    private static final int[] WAVES_LUMA = {
            26,23,36,70,30,253,250,248, 47,58,60,65,112,255,254,252,
            20,8,17,20,62,79,255,253, 23,113,17,33,61,210,248,242,
            185,79,75,61,206,205,220,227, 124,44,24,93,111,0,0,0,
            74,63,29,134,28,0,0,0, 24,37,14,79,103,0,0,0
    };

    static boolean wavesArtwork(int[] pixels, int w, int h) {
        if (w != h || w < 32 || pixels == null || (long) w * h != pixels.length) return false;
        int error = 0;
        for (int i = 0; i < 64; i++) {
            int x = (2 * (i % 8) + 1) * w / 16, y = (2 * (i / 8) + 1) * h / 16;
            int p = pixels[y * w + x];
            if ((p >>> 24) < 224) return false;
            error += Math.abs(luma(p) - WAVES_LUMA[i]);
        }
        return error <= 64 * 13;
    }

    static boolean renderArtwork(int[] px, int w, int h, int accent, int strength, int hue, int gloss) {
        int[] original = wavesArtwork(px, w, h) ? px.clone() : null;
        applyStyleMaterial(px, w, h, STYLE_ACCENT, accent, strength, hue, gloss);
        if (original == null) {
            softenArtwork(px, w, h);
            return false;
        }
        // Retain the painting's entire frame and tonal range, including lettering and badge.
        float[] hsl = new float[3];
        rgbToHsl(accent < 0 ? 0xb58ade : accent, hsl);
        int ink = shiftSubjectHue(hslToRgb(hsl[0], Math.min(.65f, hsl[1]), .30f), hue, 1f);
        int shade = shiftSubjectHue(hslToRgb(hsl[0], Math.min(.68f, hsl[1]), .71f), hue, 1f);
        float mix = clamp01(strength / 100f);
        for (int i = 0; i < px.length; i++) {
            int light = luma(original[i]);
            int tone = blend(ink, shade, clamp01(light / 92f));
            tone = blend(tone, 0xfffdfaff, clamp01((light - 92f) / 155f));
            int rgb = blend(px[i], tone, mix * (.94f - .24f * clamp01(light / 180f)));
            px[i] = (original[i] & 0xff000000) | rgb;
        }
        return true;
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
        if (flat && origin[0] >= 245 && origin[1] >= 245 && origin[2] >= 245) {
            preserveIllustrationWhites(pixels, out, w, h);
        }
        return out;
    }

    // A flattened illustration can contain white fills identical to its backing.
    // Require fine linework and varied colours before protecting enclosed regions.
    private static void preserveIllustrationWhites(int[] src, int[] out, int w, int h) {
        int busyRows = 0, colors = 0;
        boolean[] bins = new boolean[512];
        for (int y = 0; y < h; y++) {
            int strokes = 0;
            boolean dark = false;
            for (int i = y * w; i < (y + 1) * w; i++) {
                int p = out[i];
                boolean ink = (p >>> 24) >= 235 && luma(p) < 145;
                if (ink && !dark) strokes++;
                dark = ink;
                if ((p >>> 24) < 235) continue;
                int key = ((p >> 15) & 448) | ((p >> 10) & 56) | ((p >> 5) & 7);
                if (!bins[key]) {
                    bins[key] = true;
                    colors++;
                }
            }
            if (strokes >= 6) busyRows++;
        }
        if (colors < 32 || busyRows * 10 < h) return;
        boolean[] outside = new boolean[out.length];
        int[] queue = new int[out.length];
        int size = 0;
        for (int i = 0; i < out.length; i++) {
            if (out[i] == 0 && (i < w || i >= out.length - w || i % w == 0 || i % w == w - 1
                    || (src[i] >>> 24) < 235)) {
                outside[i] = true;
                queue[size++] = i;
            }
        }
        for (int j = 0; j < size; j++) {
            int i = queue[j];
            for (int y = Math.max(0, i / w - 1); y <= Math.min(h - 1, i / w + 1); y++) {
                for (int x = Math.max(0, i % w - 1); x <= Math.min(w - 1, i % w + 1); x++) {
                    int k = y * w + x;
                    if (out[k] == 0 && !outside[k]) {
                        outside[k] = true;
                        queue[size++] = k;
                    }
                }
            }
        }
        for (int i = 0; i < out.length; i++) {
            if (!outside[i] && out[i] == 0) out[i] = src[i];
        }
    }

    static final int STYLE_DEFAULT = 0;
    static final int STYLE_ACCENT = 1;
    static final int STYLE_GLASS = 2;

    // Default pearl stops calibrated from 91 deduplicated adapted icons:
    // High-key pearl white body, dreamy 3-color pastel pearl (lavender, warm apricot, sakura pink), zero cyan.
    static int[] themePalette() {
        return new int[]{0xffe9c8fc, 0xfffcfafe, 0xffffc2e4, 0xffbfa0e8, 0xffffe2b0, 0xffe8cef7, 0xff7951bd};
    }

    static int[] glassPalette() {
        return new int[]{0xfff3e4fa, 0xfffefeff, 0xfff6e6fc, 0xffd7c8ea, 0xfff8f2fc, 0xffffffff, 0xffa694c8};
    }

    static int[] accentPalette(int accent) {
        if (accent < 0) return themePalette();
        float[] hsl = new float[3];
        rgbToHsl(accent, hsl);
        boolean ultraPale = isUltraPalePastel(accent);
        float accH = ultraPale && hsl[0] >= 260f && hsl[0] <= 290f ? (hsl[0] + 8f) % 360f : hsl[0];
        float effS = effectiveHslSaturation(accent, hsl[1]);
        float baseS = effS < 0.08f ? effS : Math.max(0.28f, Math.min(0.78f, effS));
        int top = 0xff000000 | hslToRgb(accH, baseS * 0.88f, 0.86f);
        int edge = 0xff000000 | hslToRgb(accH, baseS * 0.92f, 0.80f);
        int relief = 0xff000000 | hslToRgb(accH, baseS * 0.85f, 0.71f);
        int analog = 0xff000000 | hslToRgb((accH + 24f) % 360f, baseS * 0.65f, 0.90f);
        int soft = 0xff000000 | hslToRgb(accH, baseS * 0.55f, 0.91f);
        int ink = 0xff000000 | hslToRgb(accH, Math.min(0.82f, baseS * 0.95f), 0.54f);
        return new int[]{top, 0xfffcfcfe, edge, relief, analog, soft, ink};
    }

    static int[] shiftPaletteHue(int[] palette, int hueShiftDeg) {
        if (palette == null) return null;
        int deg = ((hueShiftDeg % 360) + 360) % 360;
        if (deg == 0) return palette;
        int[] out = palette.clone();
        for (int i = 0; i < palette.length; i++) {
            out[i] = shiftSubjectHue(palette[i], deg, 1f);
        }
        return out;
    }

    static int shiftSubjectHue(int p, int degrees, float weight) {
        int deg = ((degrees % 360) + 360) % 360;
        if (deg == 0 || weight <= 0f) return p;
        float shift = deg / 360f;
        float r = ((p >>> 16) & 255) / 255f;
        float g = ((p >>> 8) & 255) / 255f;
        float b = (p & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        if (d <= 8f / 255f || min >= .95f) return p;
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
        int rotated = (outR << 16) | (outG << 8) | outB;
        return (p & 0xff000000) | (weight >= 1f ? rotated : blend(p, rotated, weight));
    }

    private static boolean isUltraPalePastel(int accent) {
        int r = (accent >>> 16) & 255;
        int g = (accent >>> 8) & 255;
        int b = accent & 255;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return (max + min) / 510f > 0.88f && (max - min) < 35;
    }

    private static float effectiveHslSaturation(int accent, float hslSat) {
        int r = (accent >>> 16) & 255;
        int g = (accent >>> 8) & 255;
        int b = accent & 255;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int range = max - min;
        float l = (max + min) / 510f;
        if (l > 0.88f && range < 35) {
            float cap = Math.max(0.46f, (range / 255f) * 3.2f);
            if (hslSat > cap) return cap;
        }
        return hslSat;
    }

    private static void rgbToHsl(int color, float[] out) {
        float r = ((color >>> 16) & 255) / 255f;
        float g = ((color >>> 8) & 255) / 255f;
        float b = (color & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        if (d < 1e-5f) {
            out[0] = 0f;
            out[1] = 0f;
            out[2] = l;
            return;
        }
        float s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
        float h;
        if (max == r) {
            h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
        } else if (max == g) {
            h = ((b - r) / d + 2f) * 60f;
        } else {
            h = ((r - g) / d + 4f) * 60f;
        }
        out[0] = h;
        out[1] = s;
        out[2] = l;
    }

    private static int hslToRgb(float h, float s, float l) {
        if (s < 1e-5f) {
            int v = clampByte(Math.round(l * 255f));
            return (v << 16) | (v << 8) | v;
        }
        float q = l < 0.5f ? l * (1f + s) : l + s - l * s;
        float p = 2f * l - q;
        float hn = ((h % 360f) + 360f) % 360f / 360f;
        int r = clampByte(Math.round(hueToRgb(p, q, hn + 1f / 3f) * 255f));
        int g = clampByte(Math.round(hueToRgb(p, q, hn) * 255f));
        int b = clampByte(Math.round(hueToRgb(p, q, hn - 1f / 3f) * 255f));
        return (r << 16) | (g << 8) | b;
    }

    private static final class MaterialContext {
        final int[] orig;
        final int[] alpha;
        final byte[] dist;
        final int w, h, len;
        final int gLeft, gTop, gRight, gBottom, rimStep;
        final int dominant;
        final float bodyLight, start, range;
        final float mixRatio, boost, glossScale;
        final int glossPct, hueShiftDeg;

        MaterialContext(int[] px, int w, int h, int gradStrength, int hueShiftDeg, int glossStrength) {
            this.w = w;
            this.h = h;
            long total = (long) w * h;
            this.len = total > px.length ? px.length : (int) total;
            this.orig = px.clone();
            this.alpha = new int[len];
            this.dist = new byte[len];
            this.hueShiftDeg = hueShiftDeg;
            this.mixRatio = Math.min(1f, gradStrength / 100f);
            this.boost = Math.max(0f, (gradStrength - 100) / 50f);
            this.glossPct = Math.max(0, Math.min(150, glossStrength));
            this.glossScale = this.glossPct / 100f;

            int gl = w, gt = h, gr = -1, gb = -1;
            int[] bins = new int[512];
            int peak = 0, dom = 0, count = 0;
            for (int i = 0; i < len; i++) {
                int p = px[i];
                int a = p >>> 24;
                alpha[i] = a;
                if (a > 0) {
                    dist[i] = 1;
                    int x = i % w, y = i / w;
                    if (x < gl) gl = x;
                    if (x > gr) gr = x;
                    if (y < gt) gt = y;
                    if (y > gb) gb = y;
                }
                if (a >= 128) {
                    int bin = ((p >> 15) & 448) | ((p >> 10) & 56) | ((p >> 5) & 7);
                    if (++bins[bin] > peak) {
                        peak = bins[bin];
                        dom = p;
                    }
                    count++;
                }
            }
            if (gr < gl) {
                gl = 0; gr = w - 1; gt = 0; gb = h - 1;
            }
            this.gLeft = gl;
            this.gTop = gt;
            this.gRight = gr;
            this.gBottom = gb;
            int gDim = Math.max(1, Math.min(gr - gl, gb - gt));
            this.rimStep = Math.max(1, Math.round(gDim / 48f));
            this.dominant = dom;

            // 5-ring 4-connected interior distance field: 0=transparent, 1..5=px from edge, 6=core.
            for (int step = 1; step <= 5; step++) {
                byte target = (byte) (step + 1);
                for (int i = 0; i < len; i++) {
                    if (dist[i] != step) continue;
                    int x = i % w, y = i / w;
                    if (x == 0 || y == 0 || x == w - 1 || i + w >= len || i < w) continue;
                    if (dist[i - 1] >= step && dist[i + 1] >= step
                            && dist[i - w] >= step && dist[i + w] >= step) {
                        dist[i] = target;
                    }
                }
            }

            if (count == 0) {
                this.bodyLight = 0f;
                this.start = 12f;
                this.range = 55f;
                return;
            }
            int[] histogram = new int[256];
            for (int i = 0; i < len; i++) {
                if (alpha[i] >= 128) histogram[structureDistance(px[i], dom)]++;
            }
            int pivot = 0;
            for (int n = 0; pivot < 255 && (n += histogram[pivot]) < count * .55f; pivot++) {}
            this.bodyLight = clamp01((luma(dom) - 100f) / 100f);
            this.start = Math.max(12f, pivot * .82f);
            int upper = 255;
            for (int n = 0; upper > 0 && (n += histogram[upper]) <= count / 40; upper--) {}
            this.range = Math.max(55f, Math.min(165f, upper - start));
        }

        float rimTl(int i, int x, int y) {
            int tx = x - rimStep, ty = y - rimStep;
            if (tx < 0 || ty < 0) return alpha[i] / 255f;
            long idx = (long) ty * w + tx;
            int ta = idx >= 0 && idx < len ? alpha[(int) idx] : 0;
            return Math.max(0f, (alpha[i] - ta) / 255f);
        }

        float rimBr(int i, int x, int y) {
            int bx = x + rimStep, by = y + rimStep;
            if (bx < 0 || by < 0 || bx >= w || by >= h) return alpha[i] / 255f;
            long idx = (long) by * w + bx;
            int ba = idx >= 0 && idx < len ? alpha[(int) idx] : 0;
            return Math.max(0f, (alpha[i] - ba) / 255f);
        }

        float tone(int p) {
            float t = clamp01((structureDistance(p, dominant) - start) / range);
            // Saturated logo panels need less shading than neutral ink at the same distance.
            int r = (p >>> 16) & 255, g = (p >>> 8) & 255, b = p & 255;
            int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            return t * (1.55f - .55f * t) * (1f - 0.65f * clamp01((chroma - 60f) / 100f));
        }

        float darkStroke(int p) {
            return clamp01((88f - luma(p)) / 88f) * bodyLight;
        }

        float inkWeight(int p, float stroke) {
            return Math.max(stroke, clamp01((160f - luma(p)) / 120f) * bodyLight);
        }

        int finish(int p, int color) {
            if (hueShiftDeg != 0) color = shiftSubjectHue(color, hueShiftDeg, 1f);
            if (mixRatio < 0.999f) color = blend(p, color, mixRatio);
            return (p & 0xff000000) | (color & 0xffffff);
        }
    }

    private interface PixelMaterial {
        int shade(MaterialContext ctx, int i, int p, float nx, float ny, float lx, float ly,
                float distVal, float rimTl, float rimBr, float tone, float darkStroke);
    }

    private static void forEachComponentPixel(MaterialContext ctx, int[] out, PixelMaterial material) {
        int w = ctx.w, len = ctx.len;
        if (len <= 0) return;
        float gInvX = ctx.gRight > ctx.gLeft ? 1f / (ctx.gRight - ctx.gLeft) : 0f;
        float gInvY = ctx.gBottom > ctx.gTop ? 1f / (ctx.gBottom - ctx.gTop) : 0f;
        int[] queue = new int[len];
        boolean[] seen = new boolean[len];
        for (int seed = 0; seed < len; seed++) {
            if (seen[seed] || ctx.alpha[seed] == 0) continue;
            int left = seed % w, right = left, top = seed / w, bottom = top;
            queue[0] = seed;
            seen[seed] = true;
            int size = 1;
            for (int head = 0; head < size; head++) {
                int i = queue[head], x = i % w, y = i / w;
                if (x < left) left = x;
                if (x > right) right = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
                if (x > 0) size = enqueue(ctx.orig, seen, queue, size, i - 1);
                if (x < w - 1 && i < len - 1) size = enqueue(ctx.orig, seen, queue, size, i + 1);
                if (i >= w) size = enqueue(ctx.orig, seen, queue, size, i - w);
                if (i < len - w) size = enqueue(ctx.orig, seen, queue, size, i + w);
            }
            float lInvX = right > left ? 1f / (right - left) : 0f;
            float lInvY = bottom > top ? 1f / (bottom - top) : 0f;
            for (int j = 0; j < size; j++) {
                int i = queue[j], x = i % w, y = i / w, p = ctx.orig[i];
                float lx = right > left ? (x - left) * lInvX : 0.5f;
                float ly = bottom > top ? (y - top) * lInvY : 0.5f;
                float gx = ctx.gRight > ctx.gLeft ? (x - ctx.gLeft) * gInvX : 0.5f;
                float gy = ctx.gBottom > ctx.gTop ? (y - ctx.gTop) * gInvY : 0.5f;
                float nx = 0.65f * gx + 0.35f * lx;
                float ny = 0.65f * gy + 0.35f * ly;
                int color = material.shade(ctx, i, p, nx, ny, lx, ly,
                        ctx.dist[i] & 0xff, ctx.rimTl(i, x, y), ctx.rimBr(i, x, y),
                        ctx.tone(p), ctx.darkStroke(p));
                out[i] = ctx.finish(out[i], color);
            }
        }
    }

    static void applyStyleMaterial(int[] px, int w, int h, int style, int accent,
            int gradientStrength, int gradientHue, int glossStrength) {
        if (px == null || w <= 0 || h <= 0) return;
        int clampedStrength = Math.max(0, Math.min(150, gradientStrength));
        if (clampedStrength == 0) return;
        MaterialContext ctx = new MaterialContext(px, w, h, clampedStrength, gradientHue, glossStrength);
        if (ctx.len <= 0) return;
        // Crossfade from the gloss-only result. Shade geometry still reads the untouched source.
        if (ctx.mixRatio < 1f && ctx.glossPct > 0) applyFrostedMist(px, w, h, ctx.glossPct);
        if (style == STYLE_GLASS) {
            renderGlassCrystal(ctx, px, accent);
        } else if (style == STYLE_ACCENT && accent >= 0) {
            renderAccentGradient(ctx, px, accent);
        } else {
            renderDefaultPearl(ctx, px);
        }
    }

    // Style 0 (Default): High-key pearl-white body with 3-color dreamy pastel pearl arcs
    // (lavender upper-right, warm cream-apricot left, sakura pink lower-right), zero cyan.
    private static void renderDefaultPearl(MaterialContext ctx, int[] out) {
        final int pearlWhite = 0xfffcfafe;
        final int topLav = 0xffe9c8fc;
        final int warmCream = 0xffffd196;
        final int sakuraPink = 0xffffabdc;
        final int reliefLav = 0xffbfa0e8;
        final int inkViolet = 0xff7951bd;
        final float boost = ctx.boost;
        final float gScale = ctx.glossScale;
        final boolean hasGloss = ctx.glossPct > 0;
        forEachComponentPixel(ctx, out, (c, i, p, nx, ny, lx, ly, d, rimTl, rimBr, tone, darkStroke) -> {
            float topLavT = clamp01(1f - ny * 1.48f) * clamp01(0.42f + 0.68f * nx) * (0.82f + 0.14f * boost);
            float warmArc = spot(1.30f, nx, ny, 0.10f, 0.39f, 4.5f, 5.8f) * (0.56f + 0.12f * boost);
            float pinkArc = spot(1.25f, nx, ny, 0.85f, 0.79f, 4.7f, 4.9f) * (0.60f + 0.12f * boost);
            int color = blend(pearlWhite, topLav, clamp01(topLavT));
            color = blend(color, warmCream, clamp01(warmArc));
            color = blend(color, sakuraPink, clamp01(pinkArc));
            float edgeBand = clamp01((4.2f - d) / 3.2f);
            int edgeTint = blend(blend(warmCream, topLav, clamp01(nx * 0.80f + (1f - ny) * 0.30f)),
                    sakuraPink, clamp01(ny * 0.80f + nx * 0.25f - 0.15f));
            color = blend(color, edgeTint, edgeBand * 0.32f);
            float line = c.inkWeight(p, darkStroke);
            int relief = blend(blend(reliefLav, inkViolet, line), color, 0.36f * (1f - line));
            color = blend(color, relief, tone * (1f - 0.20f * edgeBand));
            if (hasGloss) {
                float dx = nx - 0.35f;
                float dome = clamp01((0.46f - ny - 0.12f * dx * dx) / 0.14f)
                        * (0.10f + 0.11f * clamp01(1f - ny * 1.8f));
                float hl = Math.min(0.36f, (dome + 0.22f * rimTl) * gScale);
                color = blend(color, 0xffffffff, hl);
            }
            return color;
        });
    }

    // Require both light paper and a range of painted details. Flat logos retain the original shading.
    private static float illustrationWeight(MaterialContext ctx) {
        int count = 0, paper = 0, ink = 0;
        int[] mid = new int[6];
        for (int i = 0; i < ctx.len; i++) {
            if (ctx.alpha[i] < 192) continue;
            int y = luma(ctx.orig[i]);
            count++;
            if (y >= 232) paper++;
            else if (y < 80) ink++;
            if (y >= 112 && y < 208) mid[(y - 112) >> 4]++;
        }
        if (count == 0) return 0f;
        // Cap each bin so one solid fill cannot masquerade as shaded artwork.
        float coverage = 0f;
        for (int n : mid) coverage += Math.min(.03f, n / (float) count);
        return clamp01((paper / (float) count - .16f) / .19f)
                * clamp01((coverage - .105f) / .065f) * clamp01(ink / (.016f * count));
    }

    // Style 1 (Theme Accent): Neutral white body, faithful dominant accent wash (no warm pull),
    // analogous transition arc + harmonious secondary pastel glow, 2-3px tonal outline & relief.
    private static void renderAccentGradient(MaterialContext ctx, int[] out, int accent) {
        if (accent < 0) {
            renderDefaultPearl(ctx, out);
            return;
        }
        float[] hsl = new float[3];
        rgbToHsl(accent, hsl);
        boolean ultraPale = isUltraPalePastel(accent);
        float accH = ultraPale && hsl[0] >= 260f && hsl[0] <= 290f ? (hsl[0] + 8f) % 360f : hsl[0];
        float effS = effectiveHslSaturation(accent, hsl[1]);
        float baseS = effS < 0.08f ? effS : Math.max(0.28f, Math.min(0.78f, effS));
        final boolean isCool = accH >= 75f && accH <= 305f;
        final float shiftH = isCool ? (accH + 34f) % 360f : (accH - 28f + 360f) % 360f;
        final int neutralWhite = 0xfffcfcfe;
        final int accMain = hslToRgb(accH, baseS * 0.90f, 0.85f);
        final int accEdge = hslToRgb(accH, baseS * 0.90f, 0.79f);
        final int accShift = hslToRgb(shiftH, baseS * 0.78f, 0.88f);
        final int accAccent2;
        if (isCool) {
            int warmApricot = hslToRgb(34f, Math.max(0.32f, Math.min(0.80f, baseS * 0.88f)), 0.90f);
            accAccent2 = blend(0xffffd394, warmApricot, 0.40f);
        } else if (accH > 305f) {
            accAccent2 = 0xffffe5ba;
        } else {
            accAccent2 = 0xffe8cefb;
        }
        final int accRelief = hslToRgb(accH, baseS * 0.85f, 0.70f);
        final float art = illustrationWeight(ctx);
        final int shadow = hslToRgb(accH, Math.min(.76f, baseS * .88f), .39f);
        final int violet = blend(accRelief, 0xffac85df, .38f);
        final int rose = blend(0xffff80b4, accShift, .14f);
        final int fabric = hslToRgb(shiftH, Math.min(.78f, baseS * 1.22f), .72f);
        final int accInk = hslToRgb(accH, Math.min(0.82f, baseS * 0.95f), 0.52f);
        final float boost = ctx.boost;
        final float gScale = ctx.glossScale;
        final boolean hasGloss = ctx.glossPct > 0;
        forEachComponentPixel(ctx, out, (c, i, p, nx, ny, lx, ly, d, rimTl, rimBr, tone, darkStroke) -> {
            float dir = clamp01(1f - (0.78f * ny + 0.22f * nx) * 1.42f);
            float mainT = (float) Math.pow(dir, 1.30) * (0.78f + 0.16f * boost);
            int color = blend(neutralWhite, accMain, clamp01(mainT));
            float shiftT = spot(1.25f, nx, ny, 0.16f, 0.86f, 4.0f, 4.8f) * 0.76f * (0.88f + 0.18f * boost);
            color = blend(color, accShift, clamp01(shiftT));
            float accent2T = spot(1.30f, nx, ny, 0.87f, 0.68f, 5.4f, 5.8f) * 0.84f * (0.88f + 0.18f * boost);
            color = blend(color, accAccent2, clamp01(accent2T));
            float glint = spot(1f, nx, ny, 0.36f, 0.93f, 9f, 14f);
            color = blend(color, 0xffffb8e5, glint * (0.62f + 0.14f * boost));
            float outline = clamp01((3.0f - d) / 2.2f) * (0.28f + 0.15f * boost);
            color = blend(color, accEdge, outline);
            float line = c.inkWeight(p, darkStroke);
            int relief = blend(blend(accRelief, accInk, line), color, 0.10f + 0.34f * (1f - line));
            color = blend(color, relief, tone * (1f - 0.20f * outline));
            float shade = 0f;
            if (art > 0f) {
                int y = luma(p);
                float warmth = ((p >>> 16 & 255) - (p & 255)) / 55f;
                float warm = clamp01((warmth - .18f) / .82f), cool = clamp01((-warmth - .18f) / .82f);
                shade = clamp01((243f - y) / 183f);
                int paper = blend(color, neutralWhite, .52f);
                int paint = blend(violet, accMain, .32f);
                paint = blend(paint, fabric, cool * .85f);
                paint = blend(paint, blend(rose, accAccent2, clamp01((y - 128f) / 96f)), warm);
                int wash = blend(paper, paint, clamp01(shade * 1.62f + .32f * (warm + cool)));
                float stroke = clamp01((174f - y) / 146f);
                int ink = blend(shadow, rose, warm * .54f);
                color = blend(color, blend(wash, ink, stroke), art);
            }
            if (hasGloss) {
                float dome = clamp01((0.40f - ny) / 0.16f) * 0.16f;
                float hl = Math.min(0.34f, (dome + 0.22f * rimTl) * gScale * (1f - .88f * shade * art));
                color = blend(color, 0xffffffff, hl);
            }
            return color;
        });
    }

    // Style 2 (Glass Crystal): Translucent bright white body, localized pearl reflections,
    // crisp bright white rim bevel (edge brighter than core), restrained shadow, subtle diagonal sheen.
    // Strictly NO cyan/blue chromatic dispersion.
    private static void renderGlassCrystal(MaterialContext ctx, int[] out, int accent) {
        final int glassWhite = 0xfffefeff;
        final int tintA;
        final int tintB;
        final int reliefColor;
        final int inkColor;
        if (accent >= 0) {
            float[] hsl = new float[3];
            rgbToHsl(accent, hsl);
            boolean ultraPale = isUltraPalePastel(accent);
            float accH = ultraPale && hsl[0] >= 260f && hsl[0] <= 290f ? (hsl[0] + 8f) % 360f : hsl[0];
            float effS = effectiveHslSaturation(accent, hsl[1]);
            float softS = effS < 0.08f ? effS : Math.max(0.14f, Math.min(0.64f, effS));
            boolean isCool = accH >= 75f && accH <= 305f;
            tintA = hslToRgb(accH, softS * 0.78f, 0.87f);
            tintB = isCool ? 0xffffd59e : 0xffe4bdff;
            reliefColor = hslToRgb(accH, softS * 0.72f, 0.73f);
            inkColor = hslToRgb(accH, Math.min(0.78f, softS * 0.84f), 0.52f);
        } else {
            tintA = 0xffdebbff;
            tintB = 0xffffcb94;
            reliefColor = 0xffb18ae5;
            inkColor = 0xff774aba;
        }
        final float boost = ctx.boost;
        final float gScale = ctx.glossScale;
        final boolean hasGloss = ctx.glossPct > 0;
        final float sheenScale = hasGloss ? Math.min(1.25f, 0.55f + 0.45f * gScale) : 0.35f;
        final float washAScale = accent >= 0 ? 0.74f : 0.66f;
        forEachComponentPixel(ctx, out, (c, i, p, nx, ny, lx, ly, d, rimTl, rimBr, tone, darkStroke) -> {
            float bevel = clamp01((5f - d) / 4f);
            float washA = spot(1f, nx, ny, 0.28f, 0.14f, 4.8f, 7.2f) * washAScale * (0.94f + 0.18f * boost);
            float washB = spot(1.1f, nx, ny, 0.82f, 0.49f, 9f, 11f) * 0.74f * (0.88f + 0.18f * boost);
            int color = blend(glassWhite, tintA, clamp01(washA));
            color = blend(color, tintB, clamp01(washB));
            float bounce = spot(1f, nx, ny, 0.60f, 0.87f, 7f, 13f);
            color = blend(color, 0xffffb6e0, bounce * (0.55f + 0.24f * bevel));
            float line = c.inkWeight(p, darkStroke);
            int relief = blend(reliefColor, inkColor, line);
            color = blend(color, relief, tone * (0.55f + 0.42f * line));
            float brightRim = clamp01((2.8f - d) / 1.8f) * (1f - 0.72f * tone);
            float rimStrength = clamp01(brightRim * (0.46f + 0.34f * rimTl + 0.16f * rimBr));
            color = blend(color, 0xffffffff, rimStrength);
            float s1 = clamp01(1f - Math.abs(ny + 0.52f * nx - 0.50f) * 4.8f);
            float s2 = clamp01(1f - Math.abs(ny + 0.52f * nx - 0.90f) * 7.0f);
            float sheen = clamp01((s1 * 0.34f + s2 * 0.20f) * sheenScale * (1f - 0.65f * tone));
            color = blend(color, 0xffffffff, sheen);
            if (hasGloss) {
                color = blend(color, 0xffffffff, Math.min(0.38f, rimTl * 0.36f * gScale * (1f - 0.68f * tone)));
            }
            return color;
        });
    }

    static void applyThemeGradient(int[] px, int w, int h, int[] palette, boolean glass) {
        applyThemeGradient(px, w, h, palette, glass, 100, 0);
    }

    static void applyThemeGradient(int[] px, int w, int h, int[] palette, boolean glass,
            int strengthPct, int hueShiftDeg) {
        if (px == null || w <= 0 || h <= 0 || palette == null || palette.length < 7) return;
        int clampedStrength = Math.max(0, Math.min(150, strengthPct));
        if (clampedStrength == 0) return;
        if (glass) {
            applyStyleMaterial(px, w, h, STYLE_GLASS, -1, clampedStrength, hueShiftDeg, 100);
        } else if (palette[0] == 0xffe9c8fc) {
            applyStyleMaterial(px, w, h, STYLE_DEFAULT, -1, clampedStrength, hueShiftDeg, 100);
        } else {
            applyStyleMaterial(px, w, h, STYLE_ACCENT, palette[0] & 0xffffff, clampedStrength, hueShiftDeg, 100);
        }
    }

    private static int enqueue(int[] px, boolean[] seen, int[] queue, int size, int index) {
        if (!seen[index] && (px[index] >>> 24) != 0) {
            seen[index] = true;
            queue[size++] = index;
        }
        return size;
    }

    private static float spot(float focus, float x, float y, float cx, float cy, float ax, float ay) {
        float dx = x - cx, dy = y - cy;
        float t = clamp01(1f - focus * (ax * dx * dx + ay * dy * dy));
        return t * t;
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
