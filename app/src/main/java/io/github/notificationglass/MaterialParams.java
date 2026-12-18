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
        int solidBorder
) {
    static final int DEFAULT_SOLID_ALPHA = 76;
    static final int DEFAULT_SOLID_BRIGHTNESS = 108;
    static final int DEFAULT_SOLID_SATURATION = 74;
    static final int DEFAULT_SOLID_BORDER = 140;

    static final MaterialParams STANDARD = new MaterialParams(
            100, 100, 100, 100, 100,
            DEFAULT_SOLID_ALPHA, DEFAULT_SOLID_BRIGHTNESS, DEFAULT_SOLID_SATURATION, DEFAULT_SOLID_BORDER
    );

    static final int GLASS_MIN = 0;
    static final int GLASS_MAX = 200;
    static final int SOLID_ALPHA_MIN = 40;
    static final int SOLID_ALPHA_MAX = 100;
    static final int SOLID_BRIGHTNESS_MIN = 40;
    static final int SOLID_BRIGHTNESS_MAX = 160;
    static final int SOLID_SATURATION_MIN = 0;
    static final int SOLID_SATURATION_MAX = 160;
    static final int SOLID_BORDER_MIN = 0;
    static final int SOLID_BORDER_MAX = 200;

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
                .add(Integer.toString(solidBorder));
        return values.toString();
    }

    static MaterialParams decode(String value) {
        if (value == null || value.length() > 128) {
            return null;
        }
        String[] fields = value.split(",", -1);
        if (fields.length != 9) {
            return null;
        }
        try {
            return new MaterialParams(
                    parse(fields[0], GLASS_MIN, GLASS_MAX),
                    parse(fields[1], GLASS_MIN, GLASS_MAX),
                    parse(fields[2], GLASS_MIN, GLASS_MAX),
                    parse(fields[3], GLASS_MIN, GLASS_MAX),
                    parse(fields[4], GLASS_MIN, GLASS_MAX),
                    parse(fields[5], SOLID_ALPHA_MIN, SOLID_ALPHA_MAX),
                    parse(fields[6], SOLID_BRIGHTNESS_MIN, SOLID_BRIGHTNESS_MAX),
                    parse(fields[7], SOLID_SATURATION_MIN, SOLID_SATURATION_MAX),
                    parse(fields[8], SOLID_BORDER_MIN, SOLID_BORDER_MAX)
            );
        } catch (NumberFormatException invalid) {
            return null;
        }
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
