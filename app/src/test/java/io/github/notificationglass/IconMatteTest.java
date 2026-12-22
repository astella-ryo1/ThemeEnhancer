package io.github.notificationglass;

/** Standalone pixel tests. Run with javac and java, without the Android runtime. */
public final class IconMatteTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static boolean isNearWhite(int p, int threshold) {
        return ((p >>> 16) & 255) >= threshold && ((p >>> 8) & 255) >= threshold && (p & 255) >= threshold;
    }

    private static int maxChDiff(int a, int b) {
        return Math.max(Math.abs(((a >>> 16) & 255) - ((b >>> 16) & 255)),
                Math.max(Math.abs(((a >>> 8) & 255) - ((b >>> 8) & 255)),
                        Math.abs((a & 255) - (b & 255))));
    }

    public static void main(String[] args) {
        if (IconMatte.activeEffects(3, 0, 0) != 0 || IconMatte.activeEffects(3, 150, 0) != 1
                || IconMatte.activeEffects(3, 0, 150) != 2 || IconMatte.activeEffects(0, 150, 150) != 0)
            throw new AssertionError("zero strength must bypass the effect");
        for (int radius = 0; radius <= 25; radius++) {
            float size = IconMatte.fillRatio(radius, 1.3f);
            if (size > 1 || size <= IconMatte.fillRatio(radius - 1, 1.3f)
                    || size <= IconMatte.fillRatio(radius, 1.29f)) throw new AssertionError("icon geometry");
        }
        int[] painting = new int[112 * 112];
        java.util.Arrays.fill(painting, 0xfffedcba);
        check(!IconMatte.fullArtwork(painting,112,112), "flat tile is not artwork");
        for (int i = 0; i < painting.length; i++) painting[i] = 0xff000000 | (i * 7919 & 0xffffff);
        check(IconMatte.fullArtwork(painting,112,112), "textured full layer");
        painting[0] = 0;
        check(!IconMatte.fullArtwork(painting,112,112), "padded art keeps original mask");
        painting[0] = 0xffeeeeee;
        int[] before = painting.clone();
        IconMatte.softenArtwork(painting,112,112);
        check((painting[0] >>> 24) == 0 && (painting[56] >>> 24) < 10, "soft corners and outer edge");
        for (int y = 18; y < 94; y++) for (int x = 18; x < 94; x++) {
            check(painting[y*112+x] == before[y*112+x], "face and badge unchanged");
        }
        for (int y = 1; y <= 16; y++) {
            check((painting[y*112+56] >>> 24) >= (painting[(y-1)*112+56] >>> 24), "monotone edge fade");
        }
        System.out.println("full artwork detection, fade, face and badge: passed");
        int[] scene = before.clone();
        int[] expectedScene = scene.clone();
        IconMatte.applyStyleMaterial(expectedScene,112,112,1,0xccceec,100,0,100);
        IconMatte.softenArtwork(expectedScene,112,112);
        IconMatte.renderArtwork(scene,112,112,0xccceec,100,0,100);
        check(java.util.Arrays.equals(scene, expectedScene), "unrelated artwork keeps the full scene");
        int[] portrait = new int[112 * 112];
        for (int y = 0; y < 112; y++) for (int x = 0; x < 112; x++) {
            int level = x >= 72 && y >= 73 ? 0 : x < 64 ? 35 : 235;
            portrait[y * 112 + x] = 0xff000000 | level * 0x10101;
        }
        check(!IconMatte.wavesArtwork(portrait,112,112), "similar layout alone cannot select the portrait");
        String rules = "one.app=1,other.app=2,fx.app=0.3,force.fx=2.1,keep.fx=1.0";
        check(IconMatte.mode(rules, "one.app") == IconMatte.KEEP, "keep");
        check(IconMatte.mode(rules, "other.app") == IconMatte.FORCE, "force");
        check(IconMatte.mode(rules, "app") == IconMatte.AUTO, "partial package name");
        check(IconMatte.mode(rules, "fx.app") == IconMatte.AUTO && IconMatte.effectMask(rules, "fx.app", 0) == 3, "auto with fx");
        check(IconMatte.mode(rules, "force.fx") == IconMatte.FORCE && IconMatte.effectMask(rules, "force.fx", 0) == 1, "force with fx");
        check(IconMatte.mode(rules, "keep.fx") == IconMatte.KEEP && IconMatte.effectMask(rules, "keep.fx", 3) == 0, "keep with fx 0");
        check(!IconMatte.hasExplicitEffect(rules, "one.app") && IconMatte.hasExplicitEffect(rules, "fx.app"), "explicit fx flag");
        check(IconMatte.effectMask(rules, "one.app", 2) == 2, "fallback effect mask");
        for (int n : new int[]{96, 240}) {
            for (String kind : new String[]{"flat", "linear", "split", "badge", "ring", "circle",
                    "partial", "contrast", "rounded", "painting"}) {
                int[] src = new int[n * n], expected = new int[n * n];
                boolean preserve = switch (kind) {
                    case "split", "badge", "ring", "painting" -> true;
                    default -> false;
                };
                for (int i = 0; i < src.length; i++) {
                    double x = (i % n + .5) / n - .5, y = (i / n + .5) / n - .5;
                    double r = Math.hypot(x, y);
                    boolean cross = Math.min(Math.abs(x), Math.abs(y)) < .055
                            && Math.max(Math.abs(x), Math.abs(y)) < .27;
                    boolean bar = x > .11 && x < .21 && y > .11 && y < .31;
                    int blue = 0xff1166ee;
                    int bg = switch (kind) {
                        case "linear" -> 0xff0000ec | ((int) ((x + .5) * 230) << 16)
                                | ((int) ((y + .5) * 195) << 8);
                        case "split" -> x < 0 ? blue : 0xffff0000;
                        case "badge" -> x < -.2 && y < -.2 ? -1 : blue;
                        case "circle" -> r < .36 ? blue : 0;
                        case "rounded" -> r < .55 ? blue : 0;
                        case "ring" -> r < .26 ? -1 : r < .45 ? blue : 0;
                        case "painting" -> 0xff000000 | (i * 1234567 & 0xffffff);
                        default -> blue;
                    };
                    int mark = cross && !preserve ? -1 : 0;
                    if (bar && kind.equals("partial")) mark = 0x90ffe033;
                    if (bar && kind.equals("contrast")) mark = 0xff3186ff;
                    src[i] = mark == 0 ? bg : mark;
                    expected[i] = mark;
                }
                if (kind.equals("split") || kind.equals("badge")) {
                    check(!IconMatte.plainLayer(src, n), kind + " adaptive layer");
                }
                int[] result = IconMatte.separate(src, n, n);
                check(preserve ? result == null : java.util.Arrays.equals(result, expected), kind + " " + n);
            }
            int[] badge = new int[n * n];
            for (int i = 0; i < badge.length; i++) {
                double r = Math.hypot(i % n + .5 - n / 2, i / n + .5 - n / 2);
                badge[i] = r > n * .35 || r < n * .15 ? -1 : 0xff1144dd;
            }
            int[] glyph = IconMatte.enclosedGlyph(badge, n, n);
            check(glyph != null && glyph[0] == 0 && glyph[n * n / 2 + n / 2] == -1, "closed white mark");
            check(IconMatte.plainLayer(badge, n) == false, "two concentric edges");
            System.out.println(n + "px: 12 cases passed");
        }
        int[] drawing = new int[96 * 96];
        java.util.Arrays.fill(drawing, -1);
        for (int y = 20; y < 76; y++) {
            for (int x = 20; x < 76; x++) {
                if (y == 20 || y == 75 || x <= 21 || x >= 74) drawing[y * 96 + x] = 0xff111111;
            }
        }
        check(IconMatte.separate(drawing, 96, 96)[48 * 96 + 48] == 0, "hollow logo stays open");
        for (int y = 25; y < 40; y++) {
            for (int x = 24; x < 72; x += 4) {
                drawing[y * 96 + x] = 0xff000000 | (y % 4 << 21) | ((x / 4) % 4 << 13) | (y % 7 << 5);
            }
        }
        int[] outlined = IconMatte.separate(drawing, 96, 96);
        check(outlined[0] == 0 && outlined[48 * 96 + 48] == -1, "illustration retains enclosed white");
        drawing[20 * 96 + 48] = -1;
        check(IconMatte.separate(drawing, 96, 96)[48 * 96 + 48] == 0, "open gap connects to exterior");
        System.out.println("white illustration and negative space: passed");
        int[] stops = IconMatte.themePalette();
        int[] mono = {0x00123456, -1, -1, -1, -1, 0x80ffffff, 0};
        IconMatte.applyStyleMaterial(mono, 1, 7, IconMatte.STYLE_DEFAULT, -1, 100, 0, 0);
        check(mono[0] == 0x00123456 && mono[6] == 0, "transparent padding");
        check(mono[1] != mono[3] && mono[1] != mono[4], "default top lavender fades to pearl bottom");
        check((mono[5] >>> 24) == 128, "default preserves alpha");
        int monoTopL = ((mono[1] >>> 16) & 255) * 54 + ((mono[1] >>> 8) & 255) * 183 + (mono[1] & 255) * 19;
        int monoBotL = ((mono[4] >>> 16) & 255) * 54 + ((mono[4] >>> 8) & 255) * 183 + (mono[4] & 255) * 19;
        check(monoTopL < monoBotL, "default upper wash slightly deeper than lower pearl body");

        // Verify three independent material styles on a solid square icon (24x24).
        int side = 24;
        int[] baseSq = new int[side * side];
        for (int y = 2; y < side - 2; y++) {
            for (int x = 2; x < side - 2; x++) baseSq[y * side + x] = 0xff333333;
        }
        int[] defSq = baseSq.clone();
        int[] blueSq = baseSq.clone();
        int[] mintSq = baseSq.clone();
        int[] lavSq = baseSq.clone();
        int[] glassSq = baseSq.clone();
        IconMatte.applyStyleMaterial(defSq, side, side, IconMatte.STYLE_DEFAULT, -1, 100, 0, 100);
        IconMatte.applyStyleMaterial(blueSq, side, side, IconMatte.STYLE_ACCENT, 0x5c9ce6, 100, 0, 100);
        IconMatte.applyStyleMaterial(mintSq, side, side, IconMatte.STYLE_ACCENT, 0x56c2a6, 100, 0, 100);
        IconMatte.applyStyleMaterial(lavSq, side, side, IconMatte.STYLE_ACCENT, 0xccceec, 100, 0, 100);
        IconMatte.applyStyleMaterial(glassSq, side, side, IconMatte.STYLE_GLASS, -1, 100, 0, 100);

        int solidPx = 0, defWhite = 0, blueWhite = 0, glassWhite = 0, simDefBlue = 0, simDefLav = 0, simDefGlass = 0;
        long edgeL = 0, edgeN = 0, coreL = 0, coreN = 0;
        for (int y = 2; y < side - 2; y++) {
            for (int x = 2; x < side - 2; x++) {
                int i = y * side + x;
                solidPx++;
                int dp = defSq[i], bp = blueSq[i], lp = lavSq[i], gp = glassSq[i];
                if (isNearWhite(dp, 225)) defWhite++;
                if (isNearWhite(bp, 225)) blueWhite++;
                if (isNearWhite(gp, 230)) glassWhite++;
                if (maxChDiff(dp, bp) <= 10) simDefBlue++;
                if (maxChDiff(dp, lp) <= 10) simDefLav++;
                if (maxChDiff(dp, gp) <= 10) simDefGlass++;
                int gl = ((gp >>> 16) & 255) * 54 + ((gp >>> 8) & 255) * 183 + (gp & 255) * 19;
                if (x <= 3 || x >= side - 4 || y <= 3 || y >= side - 4) { edgeL += gl; edgeN++; }
                else { coreL += gl; coreN++; }
            }
        }
        check(defWhite >= solidPx * 0.60, "default keeps pearl white majority");
        check(blueWhite >= solidPx * 0.55, "accent keeps neutral white majority");
        check(glassWhite >= solidPx * 0.70, "glass keeps bright luminous white majority");
        check(simDefBlue < solidPx * 0.75, "blue accent clearly differs from default");
        check(simDefLav < solidPx * 0.80, "lavender accent differs from default");
        check(simDefGlass < solidPx * 0.85, "glass differs from default");
        check(edgeL / (double) edgeN >= coreL / (double) coreN, "glass bright rim >= core luma");

        // Verify accent faithfully follows ice-blue & mint-green (no warm pink pull).
        int blueTop = blueSq[3 * side + side / 2];
        int mintTop = mintSq[3 * side + side / 2];
        check((blueTop & 255) > ((blueTop >>> 16) & 255) + 18, "ice-blue accent stays blue at top");
        check(((mintTop >>> 8) & 255) > ((mintTop >>> 16) & 255) + 18, "mint accent stays green at top");

        // Verify default and no-accent glass never generate cyan/blue drift.
        for (int i = 0; i < stops.length; i++) {
            int stop = stops[i];
            int r = stop >> 16 & 255, g = stop >> 8 & 255, b = stop & 255;
            check(b - r < 12 || r > g, "default palette has no cyan drift");
        }
        for (int i = 0; i < solidPx; i++) {
            int y = 2 + i / (side - 4), x = 2 + i % (side - 4);
            int p = glassSq[y * side + x];
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            check(!(g > r + 8 && b > r + 8), "glass no-accent has no cyan dispersion");
        }

        // Twin islands keep transparent gap and identical local rendering.
        int[] twin = new int[21 * 10];
        for (int y = 0; y < 10; y++) {
            java.util.Arrays.fill(twin, y * 21, y * 21 + 10, -1);
            java.util.Arrays.fill(twin, y * 21 + 11, y * 21 + 21, -1);
        }
        IconMatte.applyStyleMaterial(twin, 21, 10, IconMatte.STYLE_DEFAULT, -1, 100, 0, 100);
        for (int y = 0; y < 10; y++) {
            check(twin[y * 21 + 10] == 0, "transparent gap");
            check((twin[y * 21] >>> 24) == 255 && (twin[y * 21 + 11] >>> 24) == 255, "islands remain opaque");
        }

        // Minority/midtone/dark layers preserved across all 3 styles.
        for (int style : new int[]{IconMatte.STYLE_DEFAULT, IconMatte.STYLE_ACCENT, IconMatte.STYLE_GLASS}) {
            int[] layers = {-1, -1, -1, 0xffaaaaaa, 0xff000000};
            IconMatte.applyStyleMaterial(layers, 5, 1, style, 0x5c9ce6, 100, 0, 100);
            check(layers[2] != layers[3] && layers[3] != layers[4], "minority and midtones retained for style " + style);
            int[] inverse = {0xff000000, 0xff000000, 0xff000000, -1};
            IconMatte.applyStyleMaterial(inverse, 4, 1, style, 0x5c9ce6, 100, 0, 100);
            check(inverse[3] != inverse[0], "dark or light body for style " + style);
        }
        for (int style = 0; style <= 2; style++) {
            int[] mistOnly = baseSq.clone(), low = baseSq.clone(), noGloss = baseSq.clone();
            IconMatte.applyFrostedMist(mistOnly, side, side, 100);
            IconMatte.applyStyleMaterial(low, side, side, style, 0xccceec, 1, 0, 100);
            IconMatte.applyStyleMaterial(noGloss, side, side, style, 0xccceec, 1, 0, 0);
            check(!java.util.Arrays.equals(low, noGloss), "gloss visible at 1% gradient");
            for (int i = 0; i < low.length; i++) {
                check(maxChDiff(low[i], mistOnly[i]) <= 3, "continuous gloss at gradient start");
                check((low[i] >>> 24) == (baseSq[i] >>> 24), "low gradient alpha");
            }
        }
        System.out.println("gloss independent at 1% gradient: passed");
        int[] art = new int[100];
        java.util.Arrays.fill(art, 0xfffdfbff);
        for (int i = 0; i < 36; i++) {
            int level = 120 + (i % 6) * 16;
            art[i] = 0xff000000 | level * 0x10101;
        }
        art[40] = art[41] = 0xff222222;
        art[52] = 0xffff9080;
        art[53] = 0xff80abff;
        art[54] = 0x7ffafafa;
        for (int accent : new int[]{0xccceec, 0x56c2a6, 0xe88aa8, 0x5c9ce6}) {
            int[] painted = art.clone();
            IconMatte.applyStyleMaterial(painted, 10, 10, IconMatte.STYLE_ACCENT, accent, 100, 0, 100);
            check(isNearWhite(painted[55], 230), "illustration highlights");
            check(maxChDiff(painted[52], painted[53]) > 20, "warm and cool painted details");
            check((painted[55] >> 8 & 255) - (painted[41] >> 8 & 255) > 65, "legible ink");
            check((painted[54] >>> 24) == 127, "illustration alpha");
        }
        System.out.println("illustration highlights, ink and warm/cool details: passed");
        int[] glass = {0, -1, -1, -1, 0x80ffffff, -1, -1, -1, 0};
        IconMatte.applyStyleMaterial(glass, 3, 3, IconMatte.STYLE_GLASS, -1, 100, 0, 100);
        check(glass[0] == 0 && glass[8] == 0 && glass[4] >>> 24 == 128, "glass alpha");
        int[] pastel = {0xff90aa80, 0xff90aa80, 0xff90aa80, 0xffbfd4bf};
        IconMatte.applyStyleMaterial(pastel, 4, 1, IconMatte.STYLE_ACCENT, 0xf5e9fd, 100, 0, 100);
        check((pastel[0] >> 8 & 255) - (pastel[3] >> 8 & 255) >= 20, "pastel theme detail contrast");
        System.out.println("three independent styles (pearl, accent, glass): passed");
        int[] mist = {0x00123456, 0xffff0000, 0xff00cc44, 0xff0066ff, 0xffffffff, 0x80ff0000};
        IconMatte.applyFrostedMist(mist, 6, 1);
        check(mist[0] == 0x00123456, "gloss transparent preserved");
        int redR = (mist[1] >>> 16) & 255, redG = (mist[1] >>> 8) & 255, redB = (mist[1] & 255);
        check(redR > redG + 40 && redR > redB + 40, "gloss keeps red hue");
        int grnR = (mist[2] >>> 16) & 255, grnG = (mist[2] >>> 8) & 255, grnB = mist[2] & 255;
        check(grnG > grnR + 20 && grnG > grnB + 10, "gloss keeps green hue");
        int bluR = (mist[3] >>> 16) & 255, bluG = (mist[3] >>> 8) & 255, bluB = mist[3] & 255;
        check(bluB > bluR + 30 && bluB > bluG + 10, "gloss keeps blue hue");
        check((mist[5] >>> 24) == 0x80, "gloss preserves alpha");
        int[] box = new int[16 * 16];
        for (int y = 2; y < 14; y++) {
            for (int x = 2; x < 14; x++) {
                box[y * 16 + x] = 0xffff2222;
            }
        }
        IconMatte.applyFrostedMist(box, 16, 16);
        int topPx = box[3 * 16 + 8], botPx = box[12 * 16 + 8], rimPx = box[2 * 16 + 8];
        check(((topPx >>> 8) & 255) > ((botPx >>> 8) & 255) + 40, "gloss upper dome brighter than bottom");
        check(((rimPx >>> 8) & 255) > ((topPx >>> 8) & 255), "gloss top-left rim bevel brightest");
        check(box[0] == 0, "gloss outer transparent untouched");
        int[] over = new int[16 * 16];
        for (int y = 2; y < 14; y++) {
            for (int x = 2; x < 14; x++) over[y * 16 + x] = 0xffad80da;
        }
        IconMatte.applyGlossOverlay(over, 16, 16);
        check(((over[3 * 16 + 8] >>> 16) & 255) > ((over[12 * 16 + 8] >>> 16) & 255) + 30, "gloss overlay upper brighter");
        int[] zeroGloss = {0xff2266aa, 0xffcc4422};
        IconMatte.applyFrostedMist(zeroGloss, 2, 1, 0);
        check(zeroGloss[0] == 0xff2266aa && zeroGloss[1] == 0xffcc4422, "0% gloss leaves pixels untouched");
        int[] zeroGrad = {0xff2266aa, 0xffcc4422};
        IconMatte.applyThemeGradient(zeroGrad, 2, 1, stops, false, 0, 120);
        check(zeroGrad[0] == 0xff2266aa && zeroGrad[1] == 0xffcc4422, "0% gradient leaves pixels untouched");
        int[] halfGrad = {0xff00ff00, 0xff00ff00};
        IconMatte.applyThemeGradient(halfGrad, 2, 1, stops, false, 50, 0);
        check(halfGrad[0] != 0xff00ff00 && halfGrad[0] != stops[0], "50% gradient blends original and palette");
        for (int[] palette : new int[][] {IconMatte.themePalette(), IconMatte.accentPalette(0x62a8ec), IconMatte.glassPalette()}) {
            for (int angle : new int[] {0, 120, 240, 360}) {
                check(IconMatte.shiftSubjectHue(0x7ffafbfe, angle, 1f) == 0x7ffafbfe, "white body");
                check(IconMatte.shiftSubjectHue(0xff578abc, angle, 0f) == 0xff578abc, "protected base");
                int[] sample = {0x80223344, 0xff223344, 0xffaa0022, 0};
                int[] baseSample = sample.clone();
                IconMatte.applyThemeGradient(sample, 2, 2, palette, palette[0] == IconMatte.glassPalette()[0], 150, angle);
                IconMatte.applyThemeGradient(baseSample, 2, 2, palette, palette[0] == IconMatte.glassPalette()[0], 150, 0);
                check((sample[0] >>> 24) == 128 && sample[3] == 0, "gradient alpha");
                check((sample[0] == baseSample[0]) == (angle % 360 == 0) || (palette[0] == IconMatte.glassPalette()[0]), "top hue");
            }
        }
        System.out.println("subject hue: 3 palettes x 4 angles passed");
        int[] shifted = IconMatte.shiftPaletteHue(stops, 120);
        check(shifted[3] != stops[3] && (shifted[3] >>> 24) == 255, "hue shift rotates palette stop and keeps alpha");
        int[] noShift = IconMatte.shiftPaletteHue(stops, 360);
        check(noShift == stops, "360deg hue shift returns original palette");
        System.out.println("glossy crystal & params: 14 cases passed");

        // Boundary, null, overflow, short-array, long-array tail protection, and palette validation.
        check(!IconMatte.plainLayer(null, 16), "plainLayer null");
        check(!IconMatte.plainLayer(new int[0], 0), "plainLayer zero size");
        check(!IconMatte.plainLayer(new int[49], 7), "plainLayer size < 8");
        check(!IconMatte.plainLayer(new int[4], Integer.MAX_VALUE), "plainLayer overflow size");
        check(!IconMatte.plainLayer(new int[63], 8), "plainLayer short array");
        check(!IconMatte.plainLayer(new int[65], 8), "plainLayer long array");

        check(IconMatte.enclosedGlyph(null, 8, 8) == null, "enclosedGlyph null");
        check(IconMatte.enclosedGlyph(new int[4], 0, 4) == null, "enclosedGlyph zero w");
        check(IconMatte.enclosedGlyph(new int[4], 4, -1) == null, "enclosedGlyph negative h");
        check(IconMatte.enclosedGlyph(new int[4], Integer.MAX_VALUE, Integer.MAX_VALUE) == null, "enclosedGlyph overflow");
        check(IconMatte.enclosedGlyph(new int[3], 2, 2) == null, "enclosedGlyph short array");
        check(IconMatte.enclosedGlyph(new int[5], 2, 2) == null, "enclosedGlyph long array");

        check(IconMatte.separate(null, 16, 16) == null, "separate null");
        check(IconMatte.separate(new int[64], 8, 7) == null, "separate h < 8");
        check(IconMatte.separate(new int[513 * 8], 513, 8) == null, "separate w > 512");
        check(IconMatte.separate(new int[4], Integer.MAX_VALUE, 16) == null, "separate overflow");
        check(IconMatte.separate(new int[63], 8, 8) == null, "separate short array");
        check(IconMatte.separate(new int[65], 8, 8) == null, "separate long array");

        int[] unchanged = {0xff224466, 0xff88aa00};
        IconMatte.applyThemeGradient(null, 2, 1, stops, false);
        IconMatte.applyThemeGradient(unchanged, 0, 1, stops, false);
        IconMatte.applyThemeGradient(unchanged, 2, -1, stops, false);
        IconMatte.applyThemeGradient(unchanged, 2, 1, null, false);
        IconMatte.applyThemeGradient(unchanged, 2, 1, new int[]{0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff}, false);
        check(unchanged[0] == 0xff224466 && unchanged[1] == 0xff88aa00, "applyThemeGradient invalid args leave pixels untouched");

        int[] gradShort = {0xff112233, 0xff445566, 0xff778899};
        IconMatte.applyThemeGradient(gradShort, 4, 4, stops, false);
        int[] gradOverflow = {0xff112233, 0xff445566, 0xff778899, 0xffaabbcc};
        IconMatte.applyThemeGradient(gradOverflow, Integer.MAX_VALUE, Integer.MAX_VALUE, stops, false);

        int[] gradExact = {0xff0000ff, 0xff0000ff, 0xff00ff00, 0xff0000ff};
        int[] gradWithTail = new int[gradExact.length + 6];
        System.arraycopy(gradExact, 0, gradWithTail, 0, gradExact.length);
        for (int i = gradExact.length; i < gradWithTail.length; i++) {
            gradWithTail[i] = 0xffff0000;
        }
        IconMatte.applyThemeGradient(gradExact, 2, 2, stops, false);
        IconMatte.applyThemeGradient(gradWithTail, 2, 2, stops, false);
        for (int i = 0; i < gradExact.length; i++) {
            check(gradWithTail[i] == gradExact[i], "applyThemeGradient tail must not affect dominant/histogram at " + i);
        }
        for (int i = gradExact.length; i < gradWithTail.length; i++) {
            check(gradWithTail[i] == 0xffff0000, "applyThemeGradient must not modify tail at " + i);
        }

        int[] glossGuard = {0xff2266aa, 0xffcc4422};
        IconMatte.applyFrostedMist(null, 2, 1);
        IconMatte.applyFrostedMist(glossGuard, 0, 1);
        IconMatte.applyFrostedMist(glossGuard, 2, -2);
        check(glossGuard[0] == 0xff2266aa && glossGuard[1] == 0xffcc4422, "applyFrostedMist invalid dims untouched");
        // 65536 * 65537 overflows 32-bit int to 65536.
        int[] glossOverflow = {0xff2266aa, 0xffcc4422, 0xff112233};
        IconMatte.applyGlossOverlay(glossOverflow, 65536, 65537);
        IconMatte.applyFrostedMist(glossOverflow, Integer.MAX_VALUE, Integer.MAX_VALUE);
        int[] glossShort = {0xff2266aa, 0xffcc4422, 0xff112233};
        IconMatte.applyFrostedMist(glossShort, 4, 4);
        int[] glossTail = {0xff2266aa, 0xffcc4422, 0xff112233, 0xff445566, 0xdeadbeef};
        IconMatte.applyFrostedMist(glossTail, 2, 2);
        check(glossTail[4] == 0xdeadbeef, "applyFrostedMist must not touch tail");
        int[] overlayTail = {0xff2266aa, 0xffcc4422, 0xff112233, 0xff445566, 0xcafebabe};
        IconMatte.applyGlossOverlay(overlayTail, 2, 2);
        check(overlayTail[4] == 0xcafebabe, "applyGlossOverlay must not touch tail");
        System.out.println("bounds, overflow & tail guards: passed");
    }
}
