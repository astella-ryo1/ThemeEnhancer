package io.github.notificationglass;

import java.util.List;
import java.util.regex.Pattern;

/** Pure-Java validation, migration, and fallback helpers for config backup/restore. */
final class ConfigBackupPolicy {
    static final int MAX_ICON_RULES_LENGTH = 16000;
    private static final Pattern ICON_RULE_PATTERN =
            Pattern.compile("^[A-Za-z0-9_.]+=[012](\\.[0-3])?$");
    private static final int[] KNOWN_SCOPE_COUNTS = {6, 20, 23, 24, 25};

    private ConfigBackupPolicy() {
    }

    static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static float clampFloat(float value, float min, float max, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    static String sanitizeIconRules(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String part : raw.split(",", -1)) {
            String entry = part.trim();
            if (entry.isEmpty() || !ICON_RULE_PATTERN.matcher(entry).matches()) {
                continue;
            }
            int nextLength = out.length() == 0 ? entry.length() : out.length() + 1 + entry.length();
            if (nextLength > MAX_ICON_RULES_LENGTH) {
                break;
            }
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(entry);
        }
        return out.toString();
    }

    static String normalizeLockActiveLogo(String raw, List<String> allowedBrands) {
        if (raw == null || allowedBrands == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || "upload".equalsIgnoreCase(trimmed)) {
            return "";
        }
        return allowedBrands.contains(trimmed) ? trimmed : "";
    }

    static String normalizeShortcutAction(String raw, List<String> allowedActions) {
        if (raw == null || allowedActions == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return allowedActions.contains(trimmed) ? trimmed : "";
    }

    static boolean resolveLockPageBgSync(boolean hasPageBgSync, boolean pageBgSyncVal,
            boolean hasBouncer, boolean bouncerVal,
            boolean hasCustomBgSync, boolean customBgSyncVal,
            boolean fallback) {
        if (hasPageBgSync) {
            return pageBgSyncVal;
        }
        if (hasBouncer) {
            return bouncerVal;
        }
        if (hasCustomBgSync) {
            return customBgSyncVal;
        }
        return fallback;
    }

    static int resolveBlankTapPages(boolean hasPages, int pagesVal,
            boolean hasSwitch, boolean switchVal,
            int fallbackPages, int allMask) {
        int raw;
        if (hasPages) {
            raw = pagesVal;
        } else if (hasSwitch) {
            raw = switchVal ? allMask : 0;
        } else {
            raw = fallbackPages;
        }
        return raw & allMask;
    }

    static int inferScopeCountFromEncoded(String surfaceEncoded, String renderEncoded) {
        int fromSurface = inferScopeCountFromSurface(surfaceEncoded);
        if (fromSurface > 0) {
            return fromSurface;
        }
        return inferScopeCountFromRender(renderEncoded);
    }

    private static int inferScopeCountFromSurface(String surfaceEncoded) {
        if (surfaceEncoded == null || surfaceEncoded.isEmpty()) {
            return -1;
        }
        int len = surfaceEncoded.split(",", -1).length;
        return inferScopeCountFromSurfaceFieldCount(len);
    }

    private static int inferScopeCountFromSurfaceFieldCount(int fieldCount) {
        for (int count : KNOWN_SCOPE_COUNTS) {
            int offset = 2 + count * 2;
            if (fieldCount == offset + 6 || fieldCount == offset + 7) {
                return count;
            }
        }
        return -1;
    }

    private static int inferScopeCountFromRender(String renderEncoded) {
        if (renderEncoded == null || renderEncoded.isEmpty()) {
            return -1;
        }
        int len = renderEncoded.split(",", -1).length;
        for (int count : KNOWN_SCOPE_COUNTS) {
            if (len == 5 + count * 3) {
                return count;
            }
        }
        return -1;
    }

    static int migrateModuleScopes(int rawScopes, int savedScopeCount, int currentScopeCount, int allScopesMask) {
        if (savedScopeCount >= currentScopeCount || savedScopeCount <= 0) {
            return rawScopes & allScopesMask;
        }
        if (savedScopeCount == 24) {
            int v5Mask = (1 << 24) - 1;
            int v5 = rawScopes & v5Mask;
            return (v5 | (allScopesMask & ~v5Mask)) & allScopesMask;
        }
        if (savedScopeCount == 23) {
            int v4Mask = (1 << 23) - 1;
            int v4 = rawScopes & v4Mask;
            return (v4 | (allScopesMask & ~v4Mask)) & allScopesMask;
        }
        if (savedScopeCount == 20) {
            int v3Mask = (1 << 20) - 1;
            int v3 = rawScopes & v3Mask;
            return (v3 | ((v3 & (1 << 1)) != 0 ? (allScopesMask & ~v3Mask) : 0)) & allScopesMask;
        }
        if (savedScopeCount == 17) {
            int v2Mask = (1 << 17) - 1;
            int v2 = rawScopes & v2Mask;
            return (v2 | ((v2 & (1 << 1)) != 0 ? (allScopesMask & ~v2Mask) : 0)) & allScopesMask;
        }
        if (savedScopeCount <= 6) {
            int legacy = rawScopes & 0x3f;
            int wallpaper = legacy != 0 ? (1 << 6) : 0;
            int phone = (legacy & (1 << 2)) << 5;
            int subSettings = (legacy & (1 << 1)) != 0 ? (allScopesMask & ~0xff) : 0;
            return (legacy | wallpaper | phone | subSettings) & allScopesMask;
        }
        return rawScopes & allScopesMask;
    }

    static boolean surfaceUsesCustomBackground(String surfaceEncoded) {
        if (surfaceEncoded == null || surfaceEncoded.isEmpty()) {
            return false;
        }
        String[] fields = surfaceEncoded.split(",", -1);
        int scopeCount = inferScopeCountFromSurfaceFieldCount(fields.length);
        if (scopeCount < 0) {
            return false;
        }
        if ("4".equals(fields[1].trim())) {
            return true;
        }
        int offset = 2 + scopeCount * 2;
        for (int i = 2; i < offset; i += 2) {
            if ("4".equals(fields[i + 1].trim())) {
                return true;
            }
        }
        return false;
    }

    static String stripCustomBackgroundFromSurfaceEncoded(String surfaceEncoded) {
        if (surfaceEncoded == null || surfaceEncoded.isEmpty()) {
            return surfaceEncoded;
        }
        String[] fields = surfaceEncoded.split(",", -1);
        int scopeCount = inferScopeCountFromSurfaceFieldCount(fields.length);
        if (scopeCount < 0) {
            return surfaceEncoded;
        }
        boolean changed = false;
        if ("4".equals(fields[1].trim())) {
            fields[1] = "0";
            changed = true;
        }
        int offset = 2 + scopeCount * 2;
        for (int i = 2; i < offset; i += 2) {
            if ("4".equals(fields[i + 1].trim())) {
                fields[i + 1] = "0";
                changed = true;
            }
        }
        return changed ? String.join(",", fields) : surfaceEncoded;
    }

    static String sanitizeCustomWallpaperId(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 128 || ".".equals(trimmed)
                || trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
            return "";
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                return "";
            }
        }
        return trimmed;
    }
}
