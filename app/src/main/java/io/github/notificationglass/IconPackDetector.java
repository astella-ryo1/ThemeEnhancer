package io.github.notificationglass;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Process;
import android.provider.Settings;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Android runtime adapter for {@link IconPackPolicy} with lightweight fingerprint caching.
 */
final class IconPackDetector {
    private static final File ICONS_ZIP = new File("/data/theme/icons");
    private static final File LAUNCHER_ZIP = new File("/data/theme/com.android.launcher");
    private static final File THEME_CONFIG = new File("/data/theme/config");
    private static final Object LOCK = new Object();

    private static volatile String cachedQuickFingerprint = "";
    private static volatile IconPackPolicy.Profile cachedProfile;

    private static final IconPackPolicy.EntryPixelProbe PIXEL_PROBE = new IconPackPolicy.EntryPixelProbe() {
        @Override
        public IconPackPolicy.AlphaStats inspect(ZipFile zip, ZipEntry entry) {
            if (zip == null || entry == null) {
                return null;
            }
            boolean prev = GlobalIconStyle.beginInternalRead();
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream boundsStream = zip.getInputStream(entry)) {
                    if (boundsStream == null) {
                        return null;
                    }
                    BitmapFactory.decodeStream(boundsStream, null, bounds);
                }
                int sampleSize = IconPackPolicy.computeProbeSampleSize(bounds.outWidth, bounds.outHeight);
                if (sampleSize <= 0) {
                    return null;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sampleSize;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                Bitmap bmp;
                try (InputStream decodeStream = zip.getInputStream(entry)) {
                    if (decodeStream == null) {
                        return null;
                    }
                    bmp = BitmapFactory.decodeStream(decodeStream, null, opts);
                }
                if (bmp == null) {
                    return null;
                }
                try {
                    int w = bmp.getWidth();
                    int h = bmp.getHeight();
                    if (w <= 0 || h <= 0) {
                        return null;
                    }
                    long totalPixels = (long) w * (long) h;
                    if (totalPixels > IconPackPolicy.MAX_PROBE_PIXELS) {
                        return null;
                    }
                    int[] px = new int[(int) totalPixels];
                    bmp.getPixels(px, 0, w, 0, 0, w, h);
                    return IconPackPolicy.analyzeArgbPixels(px, w, h);
                } finally {
                    bmp.recycle();
                }
            } catch (Throwable ignored) {
                return null;
            } finally {
                GlobalIconStyle.endInternalRead(prev);
            }
        }
    };

    private IconPackDetector() {
    }

    static void invalidateCache() {
        synchronized (LOCK) {
            cachedQuickFingerprint = "";
            cachedProfile = null;
        }
    }

    static IconPackPolicy.Profile detect(Context ctx) {
        long themeFlags = readThemeFlags(ctx);
        long uxIconConfig = readUxIconConfig(ctx);
        String rawIconPackName = readIconPackName(ctx);
        boolean builtinCustom = ThemePreferences.isIconPackFromCustomTheme(ctx);
        String quickFp = IconPackPolicy.buildQuickFingerprint(
                themeFlags, uxIconConfig, rawIconPackName, builtinCustom,
                ICONS_ZIP, LAUNCHER_ZIP, THEME_CONFIG);
        IconPackPolicy.Profile existing = cachedProfile;
        if (existing != null && quickFp.equals(cachedQuickFingerprint)) {
            return existing;
        }
        synchronized (LOCK) {
            if (cachedProfile != null && quickFp.equals(cachedQuickFingerprint)) {
                return cachedProfile;
            }
            IconPackPolicy.Profile profile = IconPackPolicy.classify(
                    themeFlags, uxIconConfig, rawIconPackName, builtinCustom,
                    ICONS_ZIP, LAUNCHER_ZIP, THEME_CONFIG, PIXEL_PROBE);
            cachedQuickFingerprint = quickFp;
            cachedProfile = profile;
            return profile;
        }
    }

    static long readThemeFlags(Context ctx) {
        try {
            int userId = Process.myUid() / 100000;
            String propKey = userId > 0
                    ? ("persist.sys.themeflag." + userId)
                    : "persist.sys.themeflag";
            Class<?> spCls = Class.forName("android.os.SystemProperties");
            Method getLong = spCls.getMethod("getLong", String.class, long.class);
            Object val = getLong.invoke(null, propKey, -1L);
            if (val instanceof Long l && l >= 0L) {
                return l;
            }
        } catch (Throwable ignored) {
        }
        if (ctx != null) {
            try {
                Resources res = ctx.getResources();
                Configuration cfg = res != null ? res.getConfiguration() : null;
                if (cfg != null) {
                    Method getExtra = cfg.getClass().getMethod("getOplusExtraConfiguration");
                    Object extra = getExtra.invoke(cfg);
                    if (extra != null) {
                        Field field = extra.getClass().getField("mThemeChangedFlags");
                        Object flags = field.get(extra);
                        if (flags instanceof Number n && n.longValue() >= 0L) {
                            return n.longValue();
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return -1L;
    }

    static long readUxIconConfig(Context ctx) {
        if (ctx == null) {
            return -1L;
        }
        try {
            return Settings.System.getLong(
                    ctx.getContentResolver(), ThemePreferences.KEY_UX_ICON_CONFIG, -1L);
        } catch (Throwable ignored) {
            return -1L;
        }
    }

    static String readIconPackName(Context ctx) {
        if (ctx == null) {
            return "";
        }
        try {
            String value = Settings.System.getString(
                    ctx.getContentResolver(), ThemePreferences.KEY_ICON_PACK_NAME);
            return value != null ? value : "";
        } catch (Throwable ignored) {
            return "";
        }
    }
}
