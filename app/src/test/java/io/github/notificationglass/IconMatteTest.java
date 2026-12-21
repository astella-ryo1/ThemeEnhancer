package io.github.notificationglass;

/** Standalone pixel tests. Run with javac and java, without the Android runtime. */
public final class IconMatteTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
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
        int[] stops = IconMatte.themePalette();
        int[] mono = {0x00123456, -1, -1, -1, -1, 0x80ffffff, 0};
        IconMatte.applyThemeGradient(mono, 1, 7, stops, false);
        check(mono[0] == 0x00123456 && mono[6] == 0, "transparent padding");
        check(mono[1] == stops[0] && mono[3] != mono[1], "gradient follows visible bounds");
        check(mono[4] == stops[1] && mono[5] >>> 24 == 128, "neutral lower body and alpha");
        for (int[] palette : new int[][]{stops, IconMatte.accentPalette(0x188b48), IconMatte.glassPalette()}) {
            boolean glass = palette[0] == IconMatte.glassPalette()[0];
            int[] solid = new int[100];
            java.util.Arrays.fill(solid, 0xffff0000);
            IconMatte.applyThemeGradient(solid, 10, 10, palette, glass);
            int whites = 0;
            for (int pixel : solid) {
                if ((pixel >> 16 & 255) >= 240 && (pixel >> 8 & 255) >= 240 && (pixel & 255) >= 240) whites++;
            }
            check(whites >= 60, "white majority even on solid red");
            int[] layers = {-1, -1, -1, 0xffaaaaaa, 0xff000000};
            IconMatte.applyThemeGradient(layers, 5, 1, palette, glass);
            check(layers[2] != layers[3] && layers[3] != layers[4], "minority and midtones retained");
            int[] inverse = {0xff000000, 0xff000000, 0xff000000, -1};
            IconMatte.applyThemeGradient(inverse, 4, 1, palette, glass);
            check(inverse[0] == layers[0] && inverse[3] != inverse[0], "dark or light body");
        }
        int[] green = IconMatte.accentPalette(0x008000);
        check((green[0] >> 8 & 255) > (green[0] & 255) && green[1] == 0xfffcfcfe, "accent stays local");
        int[] glass = {0, -1, -1, -1, 0x80ffffff, -1, -1, -1, 0};
        IconMatte.applyThemeGradient(glass, 3, 3, IconMatte.glassPalette(), true);
        check(glass[0] == 0 && glass[8] == 0 && glass[4] >>> 24 == 128, "glass alpha");
        check(glass[3] != glass[5] && glass[7] != glass[3], "glass reflection and shading");
        int[] pastel = {0xff90aa80, 0xff90aa80, 0xff90aa80, 0xffbfd4bf};
        IconMatte.applyThemeGradient(pastel, 4, 1, IconMatte.accentPalette(0xf5e9fd), false);
        check((pastel[0] >> 8 & 255) - (pastel[3] >> 8 & 255) >= 32, "pastel theme detail contrast");
        System.out.println("white gradients: 16 cases passed");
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
                IconMatte.applyThemeGradient(sample, 2, 2, palette, palette[0] == 0xffe0e5ff, 150, angle);
                check((sample[0] >>> 24) == 128 && sample[3] == 0, "gradient alpha");
                check((sample[0] == (palette[0] & 0xffffff | 0x80000000)) == (angle % 360 == 0), "top hue");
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
