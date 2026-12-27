package io.github.notificationglass;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

record ThemeIdentity(boolean applied, String wallpaperId, boolean customIcons) {
    private static final File CONFIG = new File("/data/theme/config");
    private static final Section EMPTY = new Section("", false, false);
    private static volatile Snapshot cached;
    private static volatile String lastDiagnostic = "";

    private record Snapshot(long modified, long length, String uuid, ThemeIdentity identity) {}

    static ThemeIdentity current(String uuid) {
        long modified;
        long length;
        String raw;
        try {
            modified = CONFIG.lastModified();
            length = CONFIG.length();
            Snapshot snapshot = cached;
            if (snapshot != null && snapshot.modified() == modified && snapshot.length() == length
                    && snapshot.uuid().equals(uuid)) {
                return snapshot.identity();
            }
            raw = length > 0 ? new String(Files.readAllBytes(CONFIG.toPath()), StandardCharsets.UTF_8) : null;
        } catch (IOException | RuntimeException unavailable) {
            return fallback(uuid, "config unreadable");
        }

        ThemeIdentity identity;
        if (raw == null) {
            identity = fallback(uuid, "config missing or empty");
        } else {
            try {
                identity = parse(new JSONObject(raw), uuid);
            } catch (JSONException | RuntimeException malformed) {
                // The theme service can replace the file in place. Retry even when size and timestamp match.
                return fallback(uuid, "config invalid JSON");
            }
        }
        cached = new Snapshot(modified, length, uuid, identity);
        return identity;
    }

    private static ThemeIdentity fallback(String uuid, String reason) {
        ThemeIdentity identity = resolve(EMPTY, EMPTY, EMPTY, EMPTY, uuid);
        report(reason, uuid, identity);
        return identity;
    }

    private static ThemeIdentity parse(JSONObject data, String uuid) {
        Section lock = section(data, "lock");
        Section other = section(data, "other");
        Section wallpaper = section(data, "wallpaper");
        Section icons = section(data, "icons");
        ThemeIdentity identity = resolve(lock, other, wallpaper, icons, uuid);
        boolean unexpected = lock.malformed() || other.malformed() || wallpaper.malformed() || icons.malformed()
                || (!data.has("lock") && !data.has("other") && !data.has("wallpaper") && !data.has("icons"));
        report(unexpected ? "config structure changed" : "config", uuid, identity);
        return identity;
    }

    private static void report(String reason, String uuid, ThemeIdentity identity) {
        String status = reason + (uuid.isEmpty() ? ", UUID unavailable"
                : ThemePreferences.CUSTOM_THEME_WHITELIST.contains(uuid) ? ", UUID matched" : ", UUID mismatch")
                + ", applied=" + identity.applied() + ", customIcons=" + identity.customIcons();
        if (!status.equals(lastDiagnostic)) {
            lastDiagnostic = status;
            Log.i("NotificationGlass", "Theme detection: " + status);
        }
    }

    record Section(String customId, boolean foreign, boolean malformed) {
        boolean selected() {
            return !customId.isEmpty() || foreign;
        }
    }

    private static Section section(JSONObject data, String key) {
        if (data.isNull(key)) return EMPTY;
        JSONArray entries = data.optJSONArray(key);
        JSONObject single = data.optJSONObject(key);
        String custom = "";
        boolean foreign = false;
        boolean malformed = entries == null;
        int count = entries != null ? entries.length() : single != null ? 1 : 0;
        for (int i = 0; i < count; i++) {
            JSONObject item = entries == null ? single : entries.optJSONObject(i);
            String id = item != null && item.opt("fromPkg") instanceof String value ? value.trim() : "";
            if (id.isEmpty()) {
                malformed = true;
            } else if (ThemePreferences.CUSTOM_THEME_WHITELIST.contains(id)) {
                if (custom.isEmpty()) custom = id;
            } else {
                foreign = true;
            }
        }
        return new Section(custom, foreign, malformed);
    }

    static ThemeIdentity resolve(Section lock, Section other, Section wallpaper, Section icons, String uuid) {
        boolean known = ThemePreferences.CUSTOM_THEME_WHITELIST.contains(uuid);
        String selected = lock.customId().isEmpty() ? other.customId() : lock.customId();
        // Whole-theme apply can leave both arrays empty. An explicit foreign selection wins over a stale UUID.
        if (known && !lock.selected() && !other.selected()) {
            selected = uuid;
        }
        String artwork = wallpaper.customId().isEmpty() ? selected : wallpaper.customId();
        boolean customIcons = icons.selected() ? !icons.foreign() : known;
        return new ThemeIdentity(!selected.isEmpty(), artwork, customIcons);
    }
}
