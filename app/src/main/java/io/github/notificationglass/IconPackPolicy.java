package io.github.notificationglass;

import java.io.File;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-Java icon pack classification and capability policy for ColorOS 17.
 * Strictly free of Android and org.json dependencies so it can be unit-tested on the host JVM.
 */
final class IconPackPolicy {
    static final long THEME_FLAG_THEME_ICON_BIT = 0x10L;
    static final int UX_THEME_ICON_PACK = 5;
    static final float MASK_MIN_NON_EMPTY_RATIO = 0.05f;
    static final float BACKDROP_MIN_SOLID_RATIO = 0.40f;
    static final int MAX_PROBE_EDGE = 512;
    static final long MAX_PROBE_PIXELS = (long) MAX_PROBE_EDGE * MAX_PROBE_EDGE;

    private static final String[] DRAWABLE_DIRS = {
            "res/drawable-xxhdpi/",
            "res/drawable-xhdpi/",
            "res/drawable-xxxhdpi/",
            "res/drawable-hdpi/"
    };
    private static final String COVER_BG_NAME = "iphone_style_bg.png";
    private static final String[] MASK_CANDIDATES = {
            "new_iphone_style_mask.png",
            "icon_mask.png"
    };
    private static final String[] BACKDROP_CANDIDATES = {
            "new_iphone_style_bg.png",
            "icon_bg.png"
    };

    enum IconPackType {
        CUSTOM_FULL_MASK,
        THEME_FULL_MASK,
        THEME_FRAMELESS,
        SYSTEM_DEFAULT,
        EXTERNAL_APK
    }

    static final class AlphaStats {
        final int width;
        final int height;
        final int totalPixels;
        final int nonEmptyPixels;
        final int solidPixels;

        AlphaStats(int width, int height, int totalPixels, int nonEmptyPixels, int solidPixels) {
            this.width = width;
            this.height = height;
            this.totalPixels = totalPixels;
            this.nonEmptyPixels = nonEmptyPixels;
            this.solidPixels = solidPixels;
        }

        float nonEmptyRatio() {
            return totalPixels <= 0 ? 0f : (float) nonEmptyPixels / totalPixels;
        }

        float solidRatio() {
            return totalPixels <= 0 ? 0f : (float) solidPixels / totalPixels;
        }
    }

    interface EntryPixelProbe {
        AlphaStats inspect(ZipFile zip, ZipEntry entry);
    }

    static final class Profile {
        final IconPackType type;
        final String fingerprint;
        final String backdropEntry;
        final String maskEntry;
        final String externalPackName;

        Profile(IconPackType type, String fingerprint, String backdropEntry,
                String maskEntry, String externalPackName) {
            this.type = type != null ? type : IconPackType.SYSTEM_DEFAULT;
            this.fingerprint = fingerprint != null ? fingerprint : "";
            this.backdropEntry = backdropEntry != null ? backdropEntry : "";
            this.maskEntry = maskEntry != null ? maskEntry : "";
            this.externalPackName = externalPackName != null ? externalPackName : "";
        }

        boolean supportsZipStyle() {
            return type == IconPackType.CUSTOM_FULL_MASK || type == IconPackType.THEME_FULL_MASK;
        }

        boolean supportsCustomOrnaments() {
            return type == IconPackType.CUSTOM_FULL_MASK;
        }

        boolean supportsThirdPartyMatte() {
            return type == IconPackType.CUSTOM_FULL_MASK || type == IconPackType.THEME_FULL_MASK;
        }

        boolean isBypassed() {
            return !supportsZipStyle();
        }

        String backdropFileName() {
            return basenameLower(backdropEntry);
        }

        String maskFileName() {
            return basenameLower(maskEntry);
        }

        String signatureToken() {
            return type.ordinal() + ":" + Integer.toHexString(fingerprint.hashCode());
        }

        String shortLabel() {
            switch (type) {
                case CUSTOM_FULL_MASK:
                    return "定制主题图标包";
                case THEME_FULL_MASK:
                    return "第三方主题图标包（通用适配）";
                case THEME_FRAMELESS:
                    return "无统一底板/蒙版图标包（已自动避让）";
                case SYSTEM_DEFAULT:
                    return "系统图标样式（已自动避让）";
                case EXTERNAL_APK:
                    return "外部图标包（已自动避让）";
                default:
                    return "系统图标样式（已自动避让）";
            }
        }
    }

    private IconPackPolicy() {
    }

    static int computeProbeSampleSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return 0;
        }
        long sample = 1L;
        while (sample <= (1L << 30)) {
            long sw = ((long) width + sample - 1L) / sample;
            long sh = ((long) height + sample - 1L) / sample;
            if (sw <= MAX_PROBE_EDGE && sh <= MAX_PROBE_EDGE && sw * sh <= MAX_PROBE_PIXELS) {
                return (int) sample;
            }
            sample <<= 1;
        }
        return 0;
    }

    static AlphaStats analyzeArgbPixels(int[] pixels, int w, int h) {
        if (pixels == null || w <= 0 || h <= 0) {
            return new AlphaStats(0, 0, 0, 0, 0);
        }
        long expected = (long) w * (long) h;
        int total = expected > pixels.length ? pixels.length : (int) expected;
        int nonEmpty = 0;
        int solid = 0;
        for (int i = 0; i < total; i++) {
            int a = (pixels[i] >>> 24) & 0xff;
            if (a > 16) {
                nonEmpty++;
            }
            if (a >= 160) {
                solid++;
            }
        }
        return new AlphaStats(w, h, total, nonEmpty, solid);
    }

    static int extractUxTheme(long uxIconConfig) {
        if (uxIconConfig == -1L) {
            return -1;
        }
        return (int) ((uxIconConfig >>> 4) & 0xFL);
    }

    static boolean isUxIconMode(long themeFlags, boolean hasThemeArchives) {
        if (themeFlags >= 0L) {
            return (themeFlags & THEME_FLAG_THEME_ICON_BIT) == 0L;
        }
        return !hasThemeArchives;
    }

    static String buildQuickFingerprint(long themeFlags, long uxIconConfig, String rawIconPackName,
            boolean builtinCustomIconPack, File iconsZip, File launcherZip, File configFile) {
        boolean hasThemeArchives = isReadableFile(iconsZip) || isReadableFile(launcherZip);
        boolean uxMode = isUxIconMode(themeFlags, hasThemeArchives);
        int uxTheme = extractUxTheme(uxIconConfig);
        int effectiveUxTheme = uxMode ? uxTheme : -1;
        String effectiveExternalPack = (uxMode && uxTheme == UX_THEME_ICON_PACK && rawIconPackName != null)
                ? rawIconPackName.trim()
                : "";
        return "fp1|"
                + themeFlags + "|"
                + (uxMode ? 1 : 0) + "|"
                + effectiveUxTheme + "|"
                + effectiveExternalPack + "|"
                + (builtinCustomIconPack ? 1 : 0) + "|"
                + fileStamp(iconsZip) + "|"
                + fileStamp(launcherZip) + "|"
                + fileStamp(configFile);
    }

    static Profile classify(long themeFlags, long uxIconConfig, String rawIconPackName,
            boolean builtinCustomIconPack, File iconsZip, File launcherZip, File configFile,
            EntryPixelProbe probe) {
        boolean hasThemeArchives = isReadableFile(iconsZip) || isReadableFile(launcherZip);
        String fingerprint = buildQuickFingerprint(themeFlags, uxIconConfig, rawIconPackName,
                builtinCustomIconPack, iconsZip, launcherZip, configFile);
        boolean uxMode = isUxIconMode(themeFlags, hasThemeArchives);
        int uxTheme = extractUxTheme(uxIconConfig);
        if (uxMode) {
            if (uxTheme == UX_THEME_ICON_PACK) {
                String packName = rawIconPackName != null ? rawIconPackName.trim() : "";
                return new Profile(IconPackType.EXTERNAL_APK, fingerprint, "", "", packName);
            }
            return new Profile(IconPackType.SYSTEM_DEFAULT, fingerprint, "", "", "");
        }
        if (!isReadableFile(launcherZip)) {
            return new Profile(IconPackType.THEME_FRAMELESS, fingerprint, "", "", "");
        }
        try (ZipFile zf = new ZipFile(launcherZip)) {
            if (findDrawableEntry(zf, COVER_BG_NAME) != null) {
                return new Profile(IconPackType.THEME_FRAMELESS, fingerprint, "", "", "");
            }
            ZipEntry maskEntry = findFirstCandidate(zf, MASK_CANDIDATES);
            ZipEntry backdropEntry = findFirstCandidate(zf, BACKDROP_CANDIDATES);
            if (maskEntry == null || backdropEntry == null || probe == null) {
                return new Profile(IconPackType.THEME_FRAMELESS, fingerprint, "", "", "");
            }
            AlphaStats maskStats = probe.inspect(zf, maskEntry);
            AlphaStats backdropStats = probe.inspect(zf, backdropEntry);
            if (maskStats != null && backdropStats != null
                    && maskStats.nonEmptyRatio() >= MASK_MIN_NON_EMPTY_RATIO
                    && backdropStats.solidRatio() >= BACKDROP_MIN_SOLID_RATIO) {
                IconPackType type = builtinCustomIconPack
                        ? IconPackType.CUSTOM_FULL_MASK
                        : IconPackType.THEME_FULL_MASK;
                return new Profile(type, fingerprint, backdropEntry.getName(), maskEntry.getName(), "");
            }
            return new Profile(IconPackType.THEME_FRAMELESS, fingerprint, "", "", "");
        } catch (Throwable ignored) {
            return new Profile(IconPackType.THEME_FRAMELESS, fingerprint, "", "", "");
        }
    }

    private static ZipEntry findFirstCandidate(ZipFile zf, String[] names) {
        for (String name : names) {
            ZipEntry found = findDrawableEntry(zf, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static ZipEntry findDrawableEntry(ZipFile zf, String fileName) {
        for (String dir : DRAWABLE_DIRS) {
            ZipEntry entry = zf.getEntry(dir + fileName);
            if (entry != null) {
                return entry;
            }
        }
        return null;
    }

    private static boolean isReadableFile(File file) {
        return file != null && file.isFile() && file.canRead();
    }

    private static String fileStamp(File file) {
        if (file == null || !file.isFile()) {
            return "0:0";
        }
        return file.lastModified() + ":" + file.length();
    }

    private static String basenameLower(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.toLowerCase(Locale.ROOT);
    }
}
