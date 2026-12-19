package io.github.notificationglass;

/** Standalone pixel tests. Run with javac and java, without the Android runtime. */
public final class IconMatteTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String rules = "one.app=1,other.app=2";
        check(IconMatte.mode(rules, "one.app") == IconMatte.KEEP, "keep");
        check(IconMatte.mode(rules, "other.app") == IconMatte.FORCE, "force");
        check(IconMatte.mode(rules, "app") == IconMatte.AUTO, "partial package name");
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
        check(mono[1] == stops[0] && mono[3] == stops[1], "gradient follows visible bounds");
        check(mono[2] != mono[1] && mono[2] != mono[3], "single-color gradient");
        check((mono[5] >>> 24) == 128, "alpha preserved");
        int[] layers = {0xff000000, 0xff888888, -1, 0xff000000, 0xff888888, -1};
        IconMatte.applyThemeGradient(layers, 3, 2, stops, false);
        check(layers[3] == stops[1] && layers[5] == stops[3], "body and detail");
        check((layers[3] & 255) > (layers[4] & 255) && (layers[4] & 255) > (layers[5] & 255),
                "midtones retained");
        System.out.println("theme gradient: 6 cases passed");
        int[] glass = {0, -1, -1, -1, 0x80ffffff, -1, -1, -1, 0};
        IconMatte.applyThemeGradient(glass, 3, 3, stops, true);
        check(glass[0] == 0 && glass[8] == 0 && glass[4] >>> 24 == 128, "glass alpha");
        check((glass[3] & 255) > (glass[5] & 255), "glass reflection");
        check(glass[7] != stops[1], "glass lower shading");
        int[] detail = {0xff000000, -1};
        IconMatte.applyThemeGradient(detail, 2, 1, stops, true);
        check(detail[0] != detail[1], "glass detail");
        System.out.println("glass: 4 cases passed");
    }
}
