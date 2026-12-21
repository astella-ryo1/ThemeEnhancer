package io.github.notificationglass;

import java.util.Locale;

/**
 * Unified surface color and foreground contrast calculator shared across page backgrounds,
 * cards, sub-cards, dialpad, navigation capsules, and Business Hall WebView.
 *
 * <p>Pure Java (no Android framework dependencies) so it can be verified directly by JVM unit tests.
 */
record SurfacePalette(
        int themeRgb,
        boolean nightMode,
        boolean whiteForeground,
        int pageBg,
        int cardFill,
        int cardPressed,
        int cardComposite,
        int subCardFill,
        int subCardComposite,
        int dialpadFill,
        int dialpadGlassFill,
        int dialpadStroke,
        int navFill,
        int cardBorder,
        int textPrimary,
        int textSecondary,
        int textAccent,
        int iconPrimary
) {
    /** Max relative luminance of a surface that still achieves >= 4.5:1 contrast with #FFFFFF. */
    static final double MAX_LUMINANCE_FOR_WHITE_AA = 0.1833;
    static final double MIN_TEXT_CONTRAST_AA = 4.5;
    static final double MIN_SECONDARY_CONTRAST = 3.0;

    static SurfacePalette resolve(int themeColor, boolean nightMode, boolean protectWhiteText,
            MaterialParams params) {
        MaterialParams p = params == null ? MaterialParams.STANDARD : params;
        return resolve(themeColor, nightMode, protectWhiteText,
                p.solidAlpha(), p.solidBrightness(), p.solidSaturation(), p.solidBorder());
    }

    static SurfacePalette resolve(int themeColor, boolean nightMode, boolean protectWhiteText,
            int solidAlpha, int solidBrightness, int solidSaturation, int solidBorder) {
        int rgb = themeColor & 0x00ffffff;
        boolean darkSurface = nightMode || protectWhiteText;
        int alphaPct = clamp(solidAlpha, MaterialParams.SOLID_ALPHA_MIN, MaterialParams.SOLID_ALPHA_MAX);
        int brightPct = clamp(solidBrightness, MaterialParams.SOLID_BRIGHTNESS_MIN, MaterialParams.SOLID_BRIGHTNESS_MAX);
        int satPct = clamp(solidSaturation, MaterialParams.SOLID_SATURATION_MIN, MaterialParams.SOLID_SATURATION_MAX);
        int borderPct = clamp(solidBorder, MaterialParams.SOLID_BORDER_MIN, MaterialParams.SOLID_BORDER_MAX);

        int pageBg = resolvePageColor(rgb, darkSurface, nightMode);
        float[] pageHsv = rgbToHsv(pageBg);
        boolean neutral = isNeutral(rgb);

        // 1. Primary card surface: same-hue layered elevation over pageBg, honoring user solid params
        //    while enforcing >= 4.5:1 foreground readability on the final composited surface.
        int cardAlpha = clamp(Math.round(255f * (alphaPct / 100f)), 102, 255);
        int cardRgb = resolveCardRgb(rgb, pageHsv, darkSurface, nightMode, neutral, brightPct, satPct);
        int cardFill = (cardAlpha << 24) | cardRgb;
        int cardComposite = compositeOver(cardFill, pageBg);
        if (darkSurface && relativeLuminance(cardComposite) > MAX_LUMINANCE_FOR_WHITE_AA) {
            cardRgb = clampCardRgbForWhiteContrast(cardRgb, cardAlpha, pageBg, MAX_LUMINANCE_FOR_WHITE_AA);
            cardFill = (cardAlpha << 24) | cardRgb;
            cardComposite = compositeOver(cardFill, pageBg);
        }
        int cardPressedRgb = scaleV(cardRgb, darkSurface ? 0.90f : 0.94f);
        int cardPressed = (cardAlpha << 24) | cardPressedRgb;

        // 2. Inner sub-card surface (e.g. Business Hall package tiles inside a group card):
        //    distinct tone step from cardComposite, still preserving hue and >= 4.5:1 contrast.
        int subCardAlpha = clamp(Math.round(255f * Math.min(0.92f, (alphaPct / 100f) * 0.92f)), 108, 235);
        int subCardRgb = resolveSubCardRgb(cardComposite, darkSurface, nightMode, neutral);
        int subCardFill = (subCardAlpha << 24) | subCardRgb;
        int subCardComposite = compositeOver(subCardFill, cardComposite);
        if (darkSurface && relativeLuminance(subCardComposite) > MAX_LUMINANCE_FOR_WHITE_AA) {
            subCardRgb = clampCardRgbForWhiteContrast(subCardRgb, subCardAlpha, cardComposite,
                    MAX_LUMINANCE_FOR_WHITE_AA);
            subCardFill = (subCardAlpha << 24) | subCardRgb;
            subCardComposite = compositeOver(subCardFill, cardComposite);
        }

        // 3. Dialpad surface: anchored to pageBg in HSV space (never muddy linear RGB scaling).
        int dialpadRgb = resolveDialpadRgb(pageHsv, darkSurface, nightMode, neutral);
        int dialpadFill = 0xff000000 | dialpadRgb;
        int dialpadGlassFill = 0xb8000000 | scaleV(dialpadRgb, darkSurface ? 1.10f : 1.0f);
        int dialpadStroke = darkSurface ? 0x28ffffff : 0x22000000;

        // 4. Navigation capsule & card border.
        int navRgb = scaleV(pageBg & 0x00ffffff, darkSurface ? 0.72f : 0.92f);
        int navFill = (darkSurface ? 0xd8000000 : 0xe0000000) | navRgb;
        int baseBorderAlpha = darkSurface ? 0x26 : 0x1c;
        int scaledBorderAlpha = clamp(Math.round(baseBorderAlpha * (borderPct / 100f)), 0, 0x66);
        int cardBorder = (scaledBorderAlpha << 24) | (darkSurface ? 0x00ffffff : 0x00000000);

        // 5. Foreground colors computed strictly from final composited surfaces.
        boolean whiteFg = darkSurface || contrastRatio(0xffffffff, cardComposite)
                >= contrastRatio(0xff161c26, cardComposite);
        int textPrimary = whiteFg ? 0xffffffff : 0xff161c26;
        int textSecondary = resolveSecondaryText(whiteFg, cardComposite, subCardComposite);
        int textAccent = resolveAccentText(rgb, whiteFg, neutral, cardComposite, subCardComposite);
        int iconPrimary = whiteFg ? 0xebffffff : 0xdc161c26;

        return new SurfacePalette(
                rgb,
                nightMode,
                whiteFg,
                pageBg,
                cardFill,
                cardPressed,
                cardComposite,
                subCardFill,
                subCardComposite,
                dialpadFill,
                dialpadGlassFill,
                dialpadStroke,
                navFill,
                cardBorder,
                textPrimary,
                textSecondary,
                textAccent,
                iconPrimary
        );
    }

    /**
     * Exact hue-preserving page backdrop color (unified replacement for LockWallpaper.resolvePageColor).
     */
    static int resolvePageColor(int baseColor, boolean dark, boolean nightDim) {
        int r = (baseColor >>> 16) & 0xff;
        int g = (baseColor >>> 8) & 0xff;
        int b = baseColor & 0xff;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int range = max - min;
        if (range < 8) {
            int lum = Math.round(0.299f * r + 0.587f * g + 0.114f * b);
            int out;
            if (!dark) {
                out = Math.min(242, Math.max(216, 160 + Math.round(lum * 0.28f)));
            } else if (!nightDim) {
                out = Math.min(118, Math.max(92, Math.round(lum * 0.56f)));
            } else {
                out = Math.round(lum * 0.44f);
            }
            return 0xff000000 | (out << 16) | (out << 8) | out;
        }
        float[] hsv = rgbToHsv(baseColor);
        float s = hsv[1];
        float v = hsv[2];
        if (dark && !nightDim) {
            if (s < 0.42f && v > 0.72f) {
                hsv[1] = Math.min(0.42f, Math.max(0.28f, 0.25f + s * 0.55f));
            } else {
                hsv[1] = Math.min(0.75f, s * 0.85f);
            }
            hsv[2] = Math.max(0.54f, Math.min(0.64f, v * 0.62f));
        } else if (dark) {
            if (s < 0.42f && v > 0.72f) {
                hsv[1] = Math.min(0.48f, Math.max(0.32f, 0.28f + s * 0.60f));
            } else {
                hsv[1] = Math.min(0.85f, s * 0.90f);
            }
            hsv[2] = Math.max(0.28f, Math.min(0.45f, v * 0.44f));
        } else {
            if (s < 0.35f && v > 0.80f) {
                hsv[1] = Math.min(0.22f, Math.max(0.13f, s * 1.15f + 0.04f));
                hsv[2] = Math.min(0.96f, Math.max(0.92f, v * 0.97f));
            } else {
                hsv[1] = Math.min(0.25f, s * 0.35f);
                hsv[2] = Math.max(0.88f, Math.min(0.96f, 0.80f + v * 0.16f));
            }
        }
        if (dark) {
            while (hsv[2] > 0.20f && relativeLuminance(hsvToRgb(hsv[0], hsv[1], hsv[2])) > 0.183) {
                hsv[2] = Math.max(0.20f, hsv[2] - 0.015f);
            }
        }
        return 0xff000000 | hsvToRgb(hsv[0], hsv[1], hsv[2]);
    }

    private static int resolveCardRgb(int themeRgb, float[] pageHsv, boolean darkSurface,
            boolean nightMode, boolean neutral, int brightPct, int satPct) {
        float brightScale = brightPct / 100f;
        float satScale = satPct / 100f;
        float h = pageHsv[0];
        float s;
        float v;
        if (neutral) {
            s = 0f;
            if (darkSurface) {
                float baseV = nightMode ? Math.min(0.36f, pageHsv[2] + 0.09f)
                        : Math.max(0.28f, pageHsv[2] - 0.145f);
                v = clampFloat(baseV * (0.65f + 0.35f * brightScale), 0.16f, 0.56f);
            } else {
                v = clampFloat(Math.min(0.98f, pageHsv[2] + 0.04f) * (0.85f + 0.15f * brightScale),
                        0.82f, 0.99f);
            }
            return hsvToRgb(0f, s, v);
        }
        float[] themeHsv = rgbToHsv(themeRgb);
        if (darkSurface) {
            // In light+protect mode, pageBg sits near the white-text AA ceiling, so cards step
            // cleanly deeper than pageBg (matching the popup menu surface) instead of colliding
            // with the ceiling; in night mode, cards still lift gently above the dark pageBg.
            float targetS = clampFloat(pageHsv[1] * 0.86f * satScale, 0.08f, 0.72f);
            float baseV = nightMode
                    ? clampFloat(pageHsv[2] + 0.10f, 0.34f, 0.52f)
                    : clampFloat(pageHsv[2] - 0.145f, 0.30f, 0.54f);
            // Apply user brightness slider gently around the anchored value so 108% doesn't wash out.
            float targetV = clampFloat(baseV * (0.60f + 0.40f * brightScale), 0.22f, 0.72f);
            s = targetS;
            v = targetV;
        } else {
            // True light surface (dark text): bright tinted card slightly cleaner than pageBg.
            s = clampFloat(Math.min(0.18f, themeHsv[1] * 0.28f) * satScale, 0f, 0.28f);
            v = clampFloat((pageHsv[2] + 0.03f) * (0.85f + 0.15f * brightScale), 0.88f, 0.99f);
        }
        return hsvToRgb(h, s, v);
    }

    private static int resolveSubCardRgb(int cardComposite, boolean darkSurface,
            boolean nightMode, boolean neutral) {
        float[] cardHsv = rgbToHsv(cardComposite);
        if (darkSurface) {
            // Step sub-cards gently deeper than outer card so nested tiles read clearly.
            float drop = nightMode ? 0.065f : 0.075f;
            float s = neutral ? 0f : clampFloat(cardHsv[1] * 1.06f, 0.10f, 0.75f);
            float v = clampFloat(cardHsv[2] - drop, 0.18f, 0.54f);
            return hsvToRgb(cardHsv[0], s, v);
        } else {
            float s = neutral ? 0f : clampFloat(cardHsv[1] * 1.25f, 0f, 0.24f);
            float v = clampFloat(cardHsv[2] - 0.055f, 0.80f, 0.94f);
            return hsvToRgb(cardHsv[0], s, v);
        }
    }

    private static int resolveDialpadRgb(float[] pageHsv, boolean darkSurface,
            boolean nightMode, boolean neutral) {
        if (neutral) {
            float v = darkSurface ? (nightMode ? Math.max(0.16f, pageHsv[2] - 0.06f)
                    : Math.max(0.30f, pageHsv[2] - 0.11f))
                    : Math.max(0.84f, pageHsv[2] - 0.05f);
            return hsvToRgb(0f, 0f, v);
        }
        if (darkSurface) {
            // Preserve theme hue & saturation (unlike linear RGB*0.38 which turned dialpad muddy grey),
            // sitting one clear step deeper than pageBg with >= 7:1 contrast for white digits.
            float s = clampFloat(Math.max(pageHsv[1] * 0.92f, 0.24f), 0.18f, 0.68f);
            float v = nightMode
                    ? clampFloat(pageHsv[2] - 0.07f, 0.18f, 0.34f)
                    : clampFloat(pageHsv[2] - 0.12f, 0.34f, 0.45f);
            int candidate = hsvToRgb(pageHsv[0], s, v);
            while (v > 0.18f && relativeLuminance(candidate) > 0.115) {
                v = Math.max(0.18f, v - 0.015f);
                candidate = hsvToRgb(pageHsv[0], s, v);
            }
            return candidate;
        } else {
            float s = clampFloat(pageHsv[1] * 1.10f, 0.08f, 0.24f);
            float v = clampFloat(pageHsv[2] - 0.04f, 0.84f, 0.94f);
            return hsvToRgb(pageHsv[0], s, v);
        }
    }

    private static int clampCardRgbForWhiteContrast(int rgb, int alpha, int backdropRgb, double maxLum) {
        float[] hsv = rgbToHsv(rgb);
        int candidate = rgb;
        for (int i = 0; i < 40 && hsv[2] > 0.16f; i++) {
            int comp = compositeOver((alpha << 24) | candidate, backdropRgb);
            if (relativeLuminance(comp) <= maxLum) {
                return candidate;
            }
            hsv[2] = Math.max(0.16f, hsv[2] - 0.015f);
            candidate = hsvToRgb(hsv[0], hsv[1], hsv[2]);
        }
        return candidate;
    }

    private static int resolveSecondaryText(boolean whiteFg, int cardComposite, int subCardComposite) {
        int baseRgb = whiteFg ? 0x00ffffff : 0x00161c26;
        int[] candidateAlphas = {0xc8, 0xd4, 0xe0, 0xeb, 0xf5, 0xff};
        for (int a : candidateAlphas) {
            int argb = (a << 24) | baseRgb;
            int overCard = compositeOver(argb, cardComposite);
            int overSub = compositeOver(argb, subCardComposite);
            if (contrastRatio(overCard, cardComposite) >= MIN_SECONDARY_CONTRAST
                    && contrastRatio(overSub, subCardComposite) >= MIN_SECONDARY_CONTRAST) {
                return argb;
            }
        }
        return (0xff << 24) | baseRgb;
    }

    private static int resolveAccentText(int themeRgb, boolean whiteFg, boolean neutral,
            int cardComposite, int subCardComposite) {
        float[] hsv = neutral ? new float[]{215f, 0.35f, 0.90f} : rgbToHsv(themeRgb);
        if (whiteFg) {
            // Crisp luminous tint of the theme hue, stepping toward white until >= 4.5:1 on both surfaces.
            float s = neutral ? 0.12f : clampFloat(Math.min(0.42f, hsv[1] * 0.75f), 0.18f, 0.42f);
            float v = 0.98f;
            for (int i = 0; i < 20; i++) {
                int candidate = 0xff000000 | hsvToRgb(hsv[0], s, v);
                if (contrastRatio(candidate, cardComposite) >= MIN_TEXT_CONTRAST_AA
                        && contrastRatio(candidate, subCardComposite) >= MIN_TEXT_CONTRAST_AA) {
                    return candidate;
                }
                s = Math.max(0f, s - 0.03f);
                v = Math.min(1f, v + 0.01f);
            }
            return 0xffffffff;
        } else {
            float s = neutral ? 0.55f : clampFloat(Math.max(0.55f, hsv[1]), 0.45f, 0.85f);
            float v = 0.45f;
            for (int i = 0; i < 20; i++) {
                int candidate = 0xff000000 | hsvToRgb(hsv[0], s, v);
                if (contrastRatio(candidate, cardComposite) >= MIN_TEXT_CONTRAST_AA
                        && contrastRatio(candidate, subCardComposite) >= MIN_TEXT_CONTRAST_AA) {
                    return candidate;
                }
                v = Math.max(0.15f, v - 0.03f);
            }
            return 0xff161c26;
        }
    }

    static int compositeOver(int fgArgb, int bgOpaque) {
        int a = (fgArgb >>> 24) & 0xff;
        if (a >= 255) {
            return 0xff000000 | (fgArgb & 0x00ffffff);
        }
        if (a <= 0) {
            return 0xff000000 | (bgOpaque & 0x00ffffff);
        }
        int inv = 255 - a;
        int r = (((fgArgb >>> 16) & 0xff) * a + ((bgOpaque >>> 16) & 0xff) * inv + 127) / 255;
        int g = (((fgArgb >>> 8) & 0xff) * a + ((bgOpaque >>> 8) & 0xff) * inv + 127) / 255;
        int b = ((fgArgb & 0xff) * a + (bgOpaque & 0xff) * inv + 127) / 255;
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }

    static double relativeLuminance(int rgb) {
        double r = linearize(((rgb >>> 16) & 0xff) / 255.0);
        double g = linearize(((rgb >>> 8) & 0xff) / 255.0);
        double b = linearize((rgb & 0xff) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    static double contrastRatio(int c1, int c2) {
        double l1 = relativeLuminance(c1);
        double l2 = relativeLuminance(c2);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    static String toCssRgba(int argb) {
        int a = (argb >>> 24) & 0xff;
        int r = (argb >>> 16) & 0xff;
        int g = (argb >>> 8) & 0xff;
        int b = argb & 0xff;
        return String.format(Locale.US, "rgba(%d,%d,%d,%.3f)", r, g, b, a / 255f);
    }

    static String toCssRgb(int rgb) {
        int r = (rgb >>> 16) & 0xff;
        int g = (rgb >>> 8) & 0xff;
        int b = rgb & 0xff;
        return String.format(Locale.US, "rgb(%d,%d,%d)", r, g, b);
    }

    private static double linearize(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static boolean isNeutral(int rgb) {
        int r = (rgb >>> 16) & 0xff;
        int g = (rgb >>> 8) & 0xff;
        int b = rgb & 0xff;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 8;
    }

    private static int scaleV(int rgb, float factor) {
        float[] hsv = rgbToHsv(rgb);
        hsv[2] = clampFloat(hsv[2] * factor, 0f, 1f);
        return hsvToRgb(hsv[0], hsv[1], hsv[2]);
    }

    static float[] rgbToHsv(int rgb) {
        float r = ((rgb >>> 16) & 0xff) / 255f;
        float g = ((rgb >>> 8) & 0xff) / 255f;
        float b = (rgb & 0xff) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0f;
        if (d > 1e-6f) {
            if (max == r) {
                h = 60f * (((g - b) / d) % 6f);
            } else if (max == g) {
                h = 60f * (((b - r) / d) + 2f);
            } else {
                h = 60f * (((r - g) / d) + 4f);
            }
            if (h < 0f) {
                h += 360f;
            }
        }
        float s = max <= 1e-6f ? 0f : d / max;
        return new float[]{h, s, max};
    }

    static int hsvToRgb(float h, float s, float v) {
        float hh = ((h % 360f) + 360f) % 360f;
        float ss = clampFloat(s, 0f, 1f);
        float vv = clampFloat(v, 0f, 1f);
        float c = vv * ss;
        float x = c * (1f - Math.abs((hh / 60f) % 2f - 1f));
        float m = vv - c;
        float r;
        float g;
        float b;
        if (hh < 60f) {
            r = c; g = x; b = 0f;
        } else if (hh < 120f) {
            r = x; g = c; b = 0f;
        } else if (hh < 180f) {
            r = 0f; g = c; b = x;
        } else if (hh < 240f) {
            r = 0f; g = x; b = c;
        } else if (hh < 300f) {
            r = x; g = 0f; b = c;
        } else {
            r = c; g = 0f; b = x;
        }
        int ri = clamp(Math.round((r + m) * 255f), 0, 255);
        int gi = clamp(Math.round((g + m) * 255f), 0, 255);
        int bi = clamp(Math.round((b + m) * 255f), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
