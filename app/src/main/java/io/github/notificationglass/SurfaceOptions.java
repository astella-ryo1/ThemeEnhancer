package io.github.notificationglass;

import android.content.Context;
import android.net.Uri;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

record SurfaceOptions(int cards, int background, List<Choice> scopes, BackgroundParams params) {
    static final int INHERIT = -1;
    static final int DEFAULT = 0;
    static final int COLOR = 1;
    static final int GLASS = 2;
    static final int FLAT_GLASS = 3;
    static final int LOCK = 2;

    static boolean isGlass(int mode) {
        return mode == GLASS || mode == FLAT_GLASS;
    }
    static final int PRESET = 3;
    static final int CUSTOM = 4;
    private static final String KEY = "io.github.notificationglass.surfaces";
    private static final int COUNT = ThemePreferences.SCOPE_COUNT;

    record Choice(int cards, int background) {}

    record BackgroundParams(int transparency, int layerBlur, int backdropBlur, int brightness,
            int contrast, int saturation, int blurRadius) {
        static final int DEFAULT_BLUR_RADIUS = 20;
        static final BackgroundParams STANDARD = new BackgroundParams(0, 0, 0, 100, 100, 100, DEFAULT_BLUR_RADIUS);

        BackgroundParams(int transparency, int layerBlur, int backdropBlur, int brightness,
                int contrast, int saturation) {
            this(transparency, layerBlur, backdropBlur, brightness, contrast, saturation, DEFAULT_BLUR_RADIUS);
        }
    }

    SurfaceOptions {
        scopes = List.copyOf(scopes);
    }

    static Uri uri() {
        return Settings.Global.getUriFor(KEY);
    }

    static SurfaceOptions read(Context context, RenderOptions render) {
        SurfaceOptions stored = stored(context);
        if (stored != null) {
            return stored;
        }
        boolean follows = (ThemePreferences.readLockFollow(context) & ThemePreferences.FOLLOW_WALLPAPER) != 0;
        int bits = LockWallpaper.options(context);
        List<Choice> scopes = new ArrayList<>(COUNT);
        for (int index = 0; index < ThemePreferences.LEGACY_SCOPE_COUNT; index++) {
            int background = follows && (bits & (1 << index)) == 0 ? DEFAULT : INHERIT;
            scopes.add(new Choice(INHERIT, background));
        }
        ThemePreferences.expandLegacyScopes(scopes, new Choice(INHERIT, INHERIT));
        return new SurfaceOptions(render.colorEnabled() ? COLOR : DEFAULT,
                follows ? LOCK : DEFAULT, scopes, BackgroundParams.STANDARD);
    }

    private static SurfaceOptions stored(Context context) {
        try {
            return decode(Settings.Global.getString(context.getContentResolver(), KEY));
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static boolean migrate(Context context) {
        if (stored(context) != null) {
            return true;
        }
        RenderOptions render = RenderOptions.read(context);
        boolean saved = write(context, read(context, render).encode());
        if (saved && render.perScope() && (LockWallpaper.options(context) & 1) == 0) {
            int follow = ThemePreferences.readLockFollow(context);
            if ((follow & ThemePreferences.FOLLOW_WALLPAPER) != 0) {
                ThemePreferences.writeLockFollow(context, follow & ~ThemePreferences.FOLLOW_WALLPAPER);
            }
        }
        return saved;
    }

    static boolean write(Context context, String value) {
        SurfaceOptions parsed = decode(value);
        if (parsed == null) {
            return false;
        }
        try {
            return Settings.Global.putString(context.getContentResolver(), KEY, parsed.encode());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    int cardMode(int scope, boolean perScope) {
        int override = perScope && scope >= 0 && scope < scopes.size() ? scopes.get(scope).cards() : INHERIT;
        return override == INHERIT ? cards : override;
    }

    int backgroundMode(int scope, boolean perScope) {
        int override = perScope && scope >= 0 && scope < scopes.size() ? scopes.get(scope).background() : INHERIT;
        return override == INHERIT ? background : override;
    }

    SurfaceOptions withMode(boolean card, int scope, int mode) {
        if (scope < 0) {
            return new SurfaceOptions(card ? mode : cards, card ? background : mode, scopes, params);
        }
        if (scope >= scopes.size()) {
            return this;
        }
        List<Choice> updated = new ArrayList<>(scopes);
        Choice old = scopes.get(scope);
        updated.set(scope, card ? new Choice(mode, old.background()) : new Choice(old.cards(), mode));
        return new SurfaceOptions(cards, background, updated, params);
    }

    SurfaceOptions withParams(BackgroundParams value) {
        return new SurfaceOptions(cards, background, scopes, value);
    }

    String encode() {
        StringJoiner values = new StringJoiner(",");
        values.add(Integer.toString(cards)).add(Integer.toString(background));
        for (Choice scope : scopes) {
            values.add(Integer.toString(scope.cards())).add(Integer.toString(scope.background()));
        }
        values.add(Integer.toString(params.transparency())).add(Integer.toString(params.layerBlur()))
                .add(Integer.toString(params.backdropBlur())).add(Integer.toString(params.brightness()))
                .add(Integer.toString(params.contrast())).add(Integer.toString(params.saturation()))
                .add(Integer.toString(params.blurRadius()));
        return values.toString();
    }

    static SurfaceOptions decode(String value) {
        if (value == null || value.length() > 1024) {
            return null;
        }
        String[] fields = value.split(",", -1);
        int offset = 2 + COUNT * 2;
        int legacyOffset = 2 + ThemePreferences.LEGACY_SCOPE_COUNT * 2;
        int v3Offset = 2 + ThemePreferences.V3_SCOPE_COUNT * 2;
        int v4Offset = 2 + ThemePreferences.V4_SCOPE_COUNT * 2;
        int v5Offset = 2 + ThemePreferences.V5_SCOPE_COUNT * 2;
        boolean legacy = fields.length == legacyOffset + 6 || fields.length == legacyOffset + 7;
        if (legacy) {
            offset = legacyOffset;
        } else if (fields.length == v3Offset + 6 || fields.length == v3Offset + 7) {
            offset = v3Offset;
        } else if (fields.length == v4Offset + 6 || fields.length == v4Offset + 7) {
            offset = v4Offset;
        } else if (fields.length == v5Offset + 6 || fields.length == v5Offset + 7) {
            offset = v5Offset;
        } else if (fields.length != offset + 6 && fields.length != offset + 7) {
            return null;
        }
        try {
            List<Choice> scopes = new ArrayList<>(COUNT);
            for (int i = 2; i < offset; i += 2) {
                scopes.add(new Choice(number(fields[i], INHERIT, FLAT_GLASS), number(fields[i + 1], INHERIT, CUSTOM)));
            }
            if (legacy) {
                ThemePreferences.expandLegacyScopes(scopes, new Choice(INHERIT, INHERIT));
            } else {
                ThemePreferences.expandSettingsScopes(scopes);
            }
            int blurRadius = fields.length == offset + 7 ? number(fields[offset + 6], 0, 48)
                    : BackgroundParams.DEFAULT_BLUR_RADIUS;
            return new SurfaceOptions(number(fields[0], DEFAULT, FLAT_GLASS), number(fields[1], DEFAULT, CUSTOM),
                    scopes, new BackgroundParams(number(fields[offset], 0, 100),
                            number(fields[offset + 1], 0, 100), number(fields[offset + 2], 0, 100),
                            number(fields[offset + 3], 0, 200), number(fields[offset + 4], 0, 200),
                            number(fields[offset + 5], 0, 200), blurRadius));
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static int number(String value, int minimum, int maximum) {
        int parsed = Integer.parseInt(value);
        if (parsed < minimum || parsed > maximum) {
            throw new NumberFormatException(value);
        }
        return parsed;
    }
}
