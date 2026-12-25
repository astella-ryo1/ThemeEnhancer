package io.github.notificationglass;

import android.content.Context;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.StringJoiner;

record RenderOptions(boolean perScope, boolean colorEnabled, int colorMode, int color,
        boolean immersive, List<Override> overrides) {
    static final int INHERIT = -1;
    static final int SYSTEM = 0;
    static final int LOCK = 1;
    static final int CUSTOM = 2;
    static final int FIT = 0;
    static final int FILL = 1;
    static final int DEFAULT_COLOR = 0x8c9ac2;
    private static final String KEY = "io.github.notificationglass.render_options";
    private static final int COUNT = ThemePreferences.SCOPE_COUNT;

    record Override(int colorMode, int color, int landscape) {}

    RenderOptions {
        overrides = List.copyOf(overrides);
    }

    static Uri uri() {
        return Settings.Global.getUriFor(KEY);
    }

    static RenderOptions applyBuildPolicy(RenderOptions options, boolean debugBuild) {
        if (debugBuild || options == null || !options.perScope()) {
            return options;
        }
        return new RenderOptions(false, options.colorEnabled(), options.colorMode(),
                options.color(), options.immersive(), options.overrides());
    }

    static RenderOptions read(Context context) {
        try {
            RenderOptions options = decode(Settings.Global.getString(context.getContentResolver(), KEY));
            if (options != null) {
                return applyBuildPolicy(options, BuildConfig.DEBUG);
            }
        } catch (RuntimeException unavailable) {
            // Use defaults when the settings provider is unavailable.
        }
        boolean migrated = BuildConfig.DEBUG
                && (LockWallpaper.options(context) & LockWallpaper.ALL) != LockWallpaper.ALL;
        return new RenderOptions(migrated, false, SYSTEM, DEFAULT_COLOR, false,
                Collections.nCopies(COUNT, new Override(INHERIT, DEFAULT_COLOR, INHERIT)));
    }

    static boolean write(Context context, String value) {
        RenderOptions options = decode(value);
        if (options == null) {
            return false;
        }
        try {
            return Settings.Global.putString(context.getContentResolver(), KEY, options.encode());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    int effectiveMode(int scope, boolean followsLock) {
        if (!colorEnabled) {
            return SYSTEM;
        }
        int selected = perScope && scope >= 0 && scope < overrides.size()
                ? overrides.get(scope).colorMode() : INHERIT;
        if (selected == INHERIT) {
            return colorMode != SYSTEM ? colorMode : followsLock ? LOCK : SYSTEM;
        }
        return selected;
    }

    int effectiveColor(int scope) {
        return perScope && scope >= 0 && scope < overrides.size() && overrides.get(scope).colorMode() == CUSTOM
                ? overrides.get(scope).color() : color;
    }

    boolean fills(int scope) {
        int selected = perScope && scope >= 0 && scope < overrides.size()
                ? overrides.get(scope).landscape() : INHERIT;
        return selected == INHERIT ? immersive : selected == FILL;
    }

    RenderOptions withOverride(int scope, Override value) {
        if (scope < 0 || scope >= overrides.size()) {
            return this;
        }
        List<Override> updated = new ArrayList<>(overrides);
        updated.set(scope, value);
        return new RenderOptions(perScope, colorEnabled, colorMode, color, immersive, updated);
    }

    String encode() {
        StringJoiner data = new StringJoiner(",");
        data.add(perScope ? "1" : "0").add(colorEnabled ? "1" : "0")
                .add(Integer.toString(colorMode)).add(Integer.toString(color))
                .add(immersive ? "1" : "0");
        for (Override value : overrides) {
            data.add(Integer.toString(value.colorMode())).add(Integer.toString(value.color()))
                    .add(Integer.toString(value.landscape()));
        }
        return data.toString();
    }

    static RenderOptions decode(String value) {
        if (value == null || value.length() > 1024) {
            return null;
        }
        String[] fields = value.split(",", -1);
        boolean legacy = fields.length == 5 + ThemePreferences.LEGACY_SCOPE_COUNT * 3;
        if (!legacy && fields.length != 5 + ThemePreferences.V3_SCOPE_COUNT * 3
                && fields.length != 5 + ThemePreferences.V4_SCOPE_COUNT * 3
                && fields.length != 5 + ThemePreferences.V5_SCOPE_COUNT * 3
                && fields.length != 5 + COUNT * 3) {
            return null;
        }
        try {
            boolean perScope = number(fields[0], 0, 1) == 1;
            boolean enabled = number(fields[1], 0, 1) == 1;
            int mode = number(fields[2], SYSTEM, CUSTOM);
            int color = number(fields[3], 0, 0xffffff);
            boolean immersive = number(fields[4], 0, 1) == 1;
            List<Override> overrides = new ArrayList<>(COUNT);
            for (int i = 5; i < fields.length; i += 3) {
                overrides.add(new Override(number(fields[i], INHERIT, CUSTOM),
                        number(fields[i + 1], 0, 0xffffff), number(fields[i + 2], INHERIT, FILL)));
            }
            if (legacy) {
                ThemePreferences.expandLegacyScopes(overrides, new Override(INHERIT, DEFAULT_COLOR, INHERIT));
            } else {
                ThemePreferences.expandSettingsScopes(overrides);
            }
            return new RenderOptions(perScope, enabled, mode, color, immersive, overrides);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static int number(String text, int low, int high) {
        int value = Integer.parseInt(text);
        if (value < low || value > high) {
            throw new NumberFormatException();
        }
        return value;
    }
}
