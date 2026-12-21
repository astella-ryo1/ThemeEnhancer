package io.github.notificationglass;

import java.util.Locale;

/** Standalone SurfacePalette unit tests. Run with javac/java or Gradle :app:testDebugUnitTest. */
public final class SurfacePaletteTest {

    private static final int[] SAMPLE_THEMES = {
            0x8C9AC2, // Device real theme color (soft periwinkle blue)
            0xD6C2E8, // Device real lavender theme color
            0xE8F0FE, // Very pale pastel blue
            0xFFE4EC, // Very pale pastel pink
            0x2D5BFF, // Saturated royal blue
            0x1E7F4F, // Deep forest green
            0xD95B26, // Warm orange
            0xF2D45C, // Bright yellow
            0x808080, // Mid neutral grey
            0xF5F5F5, // Near-white neutral
            0x1A1A1A  // Near-black neutral
    };

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static String hex(int argb) {
        return String.format(Locale.US, "#%08X", argb);
    }

    public static void main(String[] args) {
        testDeviceRealColorLightWithWhiteProtection();
        testAllThemesAcrossModes();
        testCompositeOverAndCssFormatting();
        System.out.println("SurfacePaletteTest PASS (all 3 test groups, 40 theme-mode combinations)");
    }

    private static void testDeviceRealColorLightWithWhiteProtection() {
        // Real device params: #8C9AC2, light mode, protectWhiteText=true,
        // solidAlpha=76, solidBrightness=108, solidSaturation=101, solidBorder=140
        SurfacePalette p = SurfacePalette.resolve(0x8C9AC2, false, true, 76, 108, 101, 140);
        System.out.printf(Locale.US,
                "REAL #8C9AC2 (light+protect): pageBg=%s cardFill=%s cardComp=%s subComp=%s dialpad=%s accent=%s%n",
                hex(p.pageBg()), hex(p.cardFill()), hex(p.cardComposite()),
                hex(p.subCardComposite()), hex(p.dialpadFill()), hex(p.textAccent()));
        System.out.printf(Locale.US,
                "CONTRAST: page=%.2f card=%.2f sub=%.2f accentOnCard=%.2f dialpad=%.2f%n",
                SurfacePalette.contrastRatio(p.textPrimary(), p.pageBg()),
                SurfacePalette.contrastRatio(p.textPrimary(), p.cardComposite()),
                SurfacePalette.contrastRatio(p.textPrimary(), p.subCardComposite()),
                SurfacePalette.contrastRatio(p.textAccent(), p.cardComposite()),
                SurfacePalette.contrastRatio(p.textPrimary(), p.dialpadFill()));

        check(p.whiteForeground(), "Expected white foreground");
        check(SurfacePalette.contrastRatio(p.textPrimary(), p.pageBg()) >= 4.5,
                "pageBg contrast < 4.5");
        check(SurfacePalette.contrastRatio(p.textPrimary(), p.cardComposite()) >= 4.5,
                "cardComposite contrast < 4.5");
        check(SurfacePalette.contrastRatio(p.textPrimary(), p.subCardComposite()) >= 4.5,
                "subCardComposite contrast < 4.5");
        check(SurfacePalette.contrastRatio(p.textAccent(), p.cardComposite()) >= 4.5,
                "textAccent contrast on card < 4.5");
        check(SurfacePalette.contrastRatio(p.textPrimary(), p.dialpadFill()) >= 7.0,
                "dialpad contrast < 7.0");

        double lumPage = SurfacePalette.relativeLuminance(p.pageBg());
        double lumCard = SurfacePalette.relativeLuminance(p.cardComposite());
        double lumSub = SurfacePalette.relativeLuminance(p.subCardComposite());
        check(lumPage - lumCard >= 0.025,
                "cardComposite should step cleanly deeper than pageBg: card=" + lumCard + " page=" + lumPage);
        check(lumCard - lumSub >= 0.015,
                "subCardComposite should separate from cardComposite: sub=" + lumSub + " card=" + lumCard);

        SurfacePalette lav = SurfacePalette.resolve(0xD6C2E8, false, true, 76, 108, 101, 140);
        System.out.printf(Locale.US,
                "REAL LAVENDER #D6C2E8 (light+protect): pageBg=%s cardComp=%s subComp=%s%n",
                hex(lav.pageBg()), hex(lav.cardComposite()), hex(lav.subCardComposite()));
        check(SurfacePalette.relativeLuminance(lav.pageBg()) - SurfacePalette.relativeLuminance(lav.cardComposite()) >= 0.025,
                "lavender cardComposite must separate from pageBg");

        int dr = (p.dialpadFill() >>> 16) & 0xff;
        int db = p.dialpadFill() & 0xff;
        check(db - dr >= 18, "dialpad should keep blue theme hue: r=" + dr + " b=" + db);
    }

    private static void testAllThemesAcrossModes() {
        for (int theme : SAMPLE_THEMES) {
            verifyContrastInvariants(SurfacePalette.resolve(theme, false, true, 76, 108, 101, 140),
                    "light+protect#" + Integer.toHexString(theme));
            verifyContrastInvariants(SurfacePalette.resolve(theme, true, true, 76, 108, 101, 140),
                    "dark#" + Integer.toHexString(theme));
            verifyContrastInvariants(SurfacePalette.resolve(theme, false, true, 100, 160, 140, 200),
                    "extremeBright#" + Integer.toHexString(theme));
            verifyContrastInvariants(SurfacePalette.resolve(theme, false, false, 76, 108, 101, 140),
                    "pureLight#" + Integer.toHexString(theme));
        }
    }

    private static void verifyContrastInvariants(SurfacePalette p, String label) {
        double cCard = SurfacePalette.contrastRatio(p.textPrimary(), p.cardComposite());
        double cSub = SurfacePalette.contrastRatio(p.textPrimary(), p.subCardComposite());
        double cAccentCard = SurfacePalette.contrastRatio(p.textAccent(), p.cardComposite());
        double cAccentSub = SurfacePalette.contrastRatio(p.textAccent(), p.subCardComposite());
        double cSecCard = SurfacePalette.contrastRatio(
                SurfacePalette.compositeOver(p.textSecondary(), p.cardComposite()), p.cardComposite());
        check(cCard >= 4.5, label + " primary/card < 4.5: " + cCard);
        check(cSub >= 4.5, label + " primary/sub < 4.5: " + cSub);
        check(cAccentCard >= 4.5, label + " accent/card < 4.5: " + cAccentCard);
        check(cAccentSub >= 4.5, label + " accent/sub < 4.5: " + cAccentSub);
        check(cSecCard >= 3.0, label + " secondary/card < 3.0: " + cSecCard);
    }

    private static void testCompositeOverAndCssFormatting() {
        check(0xff808080 == SurfacePalette.compositeOver(0x80ffffff, 0xff000000),
                "compositeOver mismatch");
        check("rgb(140,154,194)".equals(SurfacePalette.toCssRgb(0x8C9AC2)),
                "toCssRgb mismatch");
        check("rgba(140,154,194,0.502)".equals(SurfacePalette.toCssRgba(0x808C9AC2)),
                "toCssRgba mismatch");
    }
}
