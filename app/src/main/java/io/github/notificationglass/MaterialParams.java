package io.github.notificationglass;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;

import java.util.StringJoiner;

record MaterialParams(
        int glassRefraction,
        int glassDispersion,
        int glassBlur,
        int glassSpecular,
        int glassTint,
        int solidAlpha,
        int solidBrightness,
        int solidSaturation,
        int solidBorder,
        int gradientOrnament,
        int gradientGlow,
        int gradientContrast,
        int glassGyroEnabled,
        int glassGyroSensitivity,
        int glassDiurnalLight,
        int glassGrain,
        int gradientSaturation
) {
    static final int DEFAULT_SOLID_ALPHA = 76;
    static final int DEFAULT_SOLID_BRIGHTNESS = 108;
    static final int DEFAULT_SOLID_SATURATION = 74;
    static final int DEFAULT_SOLID_BORDER = 140;
    static final int DEFAULT_GRADIENT_ORNAMENT = 100;
    static final int DEFAULT_GRADIENT_GLOW = 100;
    static final int DEFAULT_GRADIENT_CONTRAST = 100;
    static final int DEFAULT_GRADIENT_SATURATION = 100;
    static final int DEFAULT_GLASS_GYRO_ENABLED = 0;
    static final int DEFAULT_GLASS_GYRO_SENSITIVITY = 100;
    static final int DEFAULT_GLASS_DIURNAL_LIGHT = 0;
    static final int DEFAULT_GLASS_GRAIN = 0;

    static final MaterialParams STANDARD = new MaterialParams(
            100, 100, 100, 100, 100,
            DEFAULT_SOLID_ALPHA, DEFAULT_SOLID_BRIGHTNESS, DEFAULT_SOLID_SATURATION, DEFAULT_SOLID_BORDER,
            DEFAULT_GRADIENT_ORNAMENT, DEFAULT_GRADIENT_GLOW, DEFAULT_GRADIENT_CONTRAST,
            DEFAULT_GLASS_GYRO_ENABLED, DEFAULT_GLASS_GYRO_SENSITIVITY, DEFAULT_GLASS_DIURNAL_LIGHT,
            DEFAULT_GLASS_GRAIN, DEFAULT_GRADIENT_SATURATION
    );

    static final int GLASS_MIN = 0;
    static final int GLASS_MAX = 200;
    static final int GLASS_GRAIN_MIN = 0;
    static final int GLASS_GRAIN_MAX = 100;
    static final int SOLID_ALPHA_MIN = 40;
    static final int SOLID_ALPHA_MAX = 100;
    static final int SOLID_BRIGHTNESS_MIN = 40;
    static final int SOLID_BRIGHTNESS_MAX = 160;
    static final int SOLID_SATURATION_MIN = 0;
    static final int SOLID_SATURATION_MAX = 160;
    static final int SOLID_BORDER_MIN = 0;
    static final int SOLID_BORDER_MAX = 200;
    static final int GRADIENT_ORNAMENT_MIN = 0;
    static final int GRADIENT_ORNAMENT_MAX = 100;
    static final int GRADIENT_GLOW_MIN = 0;
    static final int GRADIENT_GLOW_MAX = 200;
    static final int GRADIENT_CONTRAST_MIN = 40;
    static final int GRADIENT_CONTRAST_MAX = 160;
    static final int GRADIENT_SATURATION_MIN = 0;
    static final int GRADIENT_SATURATION_MAX = 160;
    static final int GLASS_FLAG_MIN = 0;
    static final int GLASS_FLAG_MAX = 1;
    static final int GLASS_GYRO_SENSITIVITY_MIN = 40;
    static final int GLASS_GYRO_SENSITIVITY_MAX = 160;

    private static final String KEY = "io.github.notificationglass.material_params";
    private static volatile MaterialParams active = STANDARD;

    static Uri uri() {
        return Settings.Global.getUriFor(KEY);
    }

    static MaterialParams current() {
        return active;
    }

    static void setActive(MaterialParams params) {
        active = params == null ? STANDARD : params;
    }

    static MaterialParams refresh(Context context) {
        MaterialParams loaded = read(context);
        active = loaded;
        return loaded;
    }

    static MaterialParams read(Context context) {
        if (context == null) {
            return STANDARD;
        }
        try {
            MaterialParams parsed = decode(Settings.Global.getString(context.getContentResolver(), KEY));
            if (parsed != null) {
                return parsed;
            }
        } catch (RuntimeException unavailable) {
            // Keep defaults when Settings.Global is unavailable.
        }
        return STANDARD;
    }

    static boolean write(Context context, String encoded) {
        MaterialParams parsed = decode(encoded);
        if (context == null || parsed == null) {
            return false;
        }
        try {
            boolean saved = Settings.Global.putString(context.getContentResolver(), KEY, parsed.encode());
            if (saved) {
                active = parsed;
            }
            return saved;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    String encode() {
        StringJoiner values = new StringJoiner(",");
        values.add(Integer.toString(glassRefraction))
                .add(Integer.toString(glassDispersion))
                .add(Integer.toString(glassBlur))
                .add(Integer.toString(glassSpecular))
                .add(Integer.toString(glassTint))
                .add(Integer.toString(solidAlpha))
                .add(Integer.toString(solidBrightness))
                .add(Integer.toString(solidSaturation))
                .add(Integer.toString(solidBorder))
                .add(Integer.toString(gradientOrnament))
                .add(Integer.toString(gradientGlow))
                .add(Integer.toString(gradientContrast))
                .add(Integer.toString(glassGyroEnabled))
                .add(Integer.toString(glassGyroSensitivity))
                .add(Integer.toString(glassDiurnalLight))
                .add(Integer.toString(glassGrain))
                .add(Integer.toString(gradientSaturation));
        return values.toString();
    }

    static MaterialParams decode(String value) {
        if (value == null || value.length() > 192) {
            return null;
        }
        String[] fields = value.split(",", -1);
        if (fields.length != 9 && fields.length != 12 && fields.length != 15
                && fields.length != 16 && fields.length != 17) {
            return null;
        }
        try {
            int gOrnament = fields.length >= 12
                    ? parse(fields[9], GRADIENT_ORNAMENT_MIN, GRADIENT_ORNAMENT_MAX)
                    : DEFAULT_GRADIENT_ORNAMENT;
            int gGlow = fields.length >= 12
                    ? parse(fields[10], GRADIENT_GLOW_MIN, GRADIENT_GLOW_MAX)
                    : DEFAULT_GRADIENT_GLOW;
            int gContrast = fields.length >= 12
                    ? parse(fields[11], GRADIENT_CONTRAST_MIN, GRADIENT_CONTRAST_MAX)
                    : DEFAULT_GRADIENT_CONTRAST;
            int gyroEnabled = fields.length >= 15
                    ? parse(fields[12], GLASS_FLAG_MIN, GLASS_FLAG_MAX)
                    : DEFAULT_GLASS_GYRO_ENABLED;
            int gyroSensitivity = fields.length >= 15
                    ? parse(fields[13], GLASS_GYRO_SENSITIVITY_MIN, GLASS_GYRO_SENSITIVITY_MAX)
                    : DEFAULT_GLASS_GYRO_SENSITIVITY;
            int diurnalLight = fields.length >= 15
                    ? parse(fields[14], GLASS_FLAG_MIN, GLASS_FLAG_MAX)
                    : DEFAULT_GLASS_DIURNAL_LIGHT;
            int grain = fields.length >= 16
                    ? parse(fields[15], GLASS_GRAIN_MIN, GLASS_GRAIN_MAX)
                    : DEFAULT_GLASS_GRAIN;
            int gSaturation = fields.length == 17
                    ? parse(fields[16], GRADIENT_SATURATION_MIN, GRADIENT_SATURATION_MAX)
                    : DEFAULT_GRADIENT_SATURATION;
            return new MaterialParams(
                    parse(fields[0], GLASS_MIN, GLASS_MAX),
                    parse(fields[1], GLASS_MIN, GLASS_MAX),
                    parse(fields[2], GLASS_MIN, GLASS_MAX),
                    parse(fields[3], GLASS_MIN, GLASS_MAX),
                    parse(fields[4], GLASS_MIN, GLASS_MAX),
                    parse(fields[5], SOLID_ALPHA_MIN, SOLID_ALPHA_MAX),
                    parse(fields[6], SOLID_BRIGHTNESS_MIN, SOLID_BRIGHTNESS_MAX),
                    parse(fields[7], SOLID_SATURATION_MIN, SOLID_SATURATION_MAX),
                    parse(fields[8], SOLID_BORDER_MIN, SOLID_BORDER_MAX),
                    gOrnament,
                    gGlow,
                    gContrast,
                    gyroEnabled,
                    gyroSensitivity,
                    diurnalLight,
                    grain,
                    gSaturation
            );
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    boolean isGlassGyroEnabled() {
        return glassGyroEnabled != 0;
    }

    boolean isGlassDiurnalLightEnabled() {
        return glassDiurnalLight != 0;
    }

    boolean hasDynamicGlassLight() {
        return glassGyroEnabled != 0 || glassDiurnalLight != 0;
    }

    int scaleTintArgb(int bodyTint) {
        int alpha = (bodyTint >>> 24) & 0xff;
        if (alpha == 0 || glassTint == 100) {
            return bodyTint;
        }
        int scaled = clamp(Math.round(alpha * (glassTint / 100f)), 0, 255);
        return (bodyTint & 0x00ffffff) | (scaled << 24);
    }

    int adjustSolidRgb(int rgb) {
        int clean = rgb & 0x00ffffff;
        if (solidBrightness == 100 && solidSaturation == 100) {
            return clean;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(0xff000000 | clean, hsv);
        hsv[1] = clampFloat(hsv[1] * (solidSaturation / 100f), 0f, 1f);
        hsv[2] = clampFloat(hsv[2] * (solidBrightness / 100f), 0f, 1f);
        return Color.HSVToColor(hsv) & 0x00ffffff;
    }

    int applySolidArgb(int rgb, int baseAlpha) {
        int adjustedRgb = adjustSolidRgb(rgb);
        int alpha = clamp(Math.round(baseAlpha * (solidAlpha / 100f)), 0, 255);
        return (alpha << 24) | adjustedRgb;
    }

    int scaleBorderAlpha(int baseAlpha) {
        return clamp(Math.round(baseAlpha * (solidBorder / 100f)), 0, 255);
    }

    int scaleGradientOrnamentAlpha(int baseAlpha) {
        return clamp(Math.round(baseAlpha * (gradientOrnament / 100f)), 0, 255);
    }

    int scaleGradientGlowAlpha(int baseAlpha) {
        return clamp(Math.round(baseAlpha * (gradientGlow / 100f)), 0, 255);
    }

    boolean hasGradientColorAdjust() {
        return gradientContrast != 100 || gradientSaturation != 100;
    }

    float adjustGradientSaturation(float s) {
        if (gradientContrast == 100 && gradientSaturation == 100) {
            return s;
        }
        float contrastFactor = 0.55f + 0.45f * (gradientContrast / 100f);
        float satFactor = gradientSaturation / 100f;
        return clampFloat(s * contrastFactor * satFactor, 0f, 1f);
    }

    float adjustGradientLightness(float l) {
        if (gradientContrast == 100) {
            return l;
        }
        float factor = gradientContrast / 100f;
        return clampFloat(0.5f + (l - 0.5f) * factor, 0.04f, 0.98f);
    }

    int adjustGradientRgb(int rgb) {
        int clean = rgb & 0x00ffffff;
        if (!hasGradientColorAdjust()) {
            return clean;
        }
        float r = ((clean >>> 16) & 0xff) / 255f;
        float g = ((clean >>> 8) & 0xff) / 255f;
        float b = (clean & 0xff) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        float h = 0f;
        float s = 0f;
        if (d >= 1e-5f) {
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = ((g - b) / d + (g < b ? 6f : 0f)) * 60f;
            } else if (max == g) {
                h = ((b - r) / d + 2f) * 60f;
            } else {
                h = ((r - g) / d + 4f) * 60f;
            }
        }
        float ns = adjustGradientSaturation(s);
        float nl = adjustGradientLightness(l);
        float c = (1f - Math.abs(2f * nl - 1f)) * ns;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = nl - c * 0.5f;
        float rr;
        float gg;
        float bb;
        if (h < 60f) {
            rr = c; gg = x; bb = 0f;
        } else if (h < 120f) {
            rr = x; gg = c; bb = 0f;
        } else if (h < 180f) {
            rr = 0f; gg = c; bb = x;
        } else if (h < 240f) {
            rr = 0f; gg = x; bb = c;
        } else if (h < 300f) {
            rr = x; gg = 0f; bb = c;
        } else {
            rr = c; gg = 0f; bb = x;
        }
        int ri = clamp(Math.round((rr + m) * 255f), 0, 255);
        int gi = clamp(Math.round((gg + m) * 255f), 0, 255);
        int bi = clamp(Math.round((bb + m) * 255f), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
    }

    private static int parse(String raw, int min, int max) {
        int parsed = Integer.parseInt(raw);
        if (parsed < min || parsed > max) {
            throw new NumberFormatException(raw);
        }
        return parsed;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
