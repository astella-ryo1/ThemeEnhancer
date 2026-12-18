package io.github.notificationglass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class CustomWallpaperStore {
    static final String AUTHORITY = "io.github.themeenhancer.custom_wallpapers";
    static final String[] PRESET_TITLES = {
            "雪景", "极光", "紫境", "Q 版·雪景", "Q 版·极光", "Q 版·紫境"
    };
    static final int PRESET_COUNT = PRESET_TITLES.length;
    private static final String DIR_NAME = "custom_wallpapers";

    private CustomWallpaperStore() {
    }

    static Uri imageUri(String id) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath("image")
                .appendPath(id == null ? "" : id)
                .build();
    }

    static File baseDir(Context context) {
        return new File(context.createDeviceProtectedStorageContext().getFilesDir(), DIR_NAME);
    }

    static File imageFile(Context context, String id) {
        if (context == null || id == null || id.isEmpty()
                || id.contains("/") || id.contains("\\") || id.contains("..")) {
            return null;
        }
        File dir = baseDir(context);
        File jpg = new File(dir, id + ".jpg");
        if (jpg.isFile()) {
            return jpg;
        }
        File png = new File(dir, id + ".png");
        if (png.isFile()) {
            return png;
        }
        return null;
    }

    static synchronized String saveThemeWallpaper(Context context, String slot, int themeId, byte[] jpeg) {
        if (context == null || slot == null || slot.isEmpty() || themeId < 0
                || jpeg == null || jpeg.length == 0) {
            return null;
        }
        String cleanSlot = slot.replaceAll("[^A-Za-z0-9_]", "");
        if (cleanSlot.isEmpty()) {
            return null;
        }
        File dir = baseDir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return null;
        }
        String prefix = "theme_" + cleanSlot + "_";
        String id = prefix + themeId + "_" + System.currentTimeMillis();
        File outFile = new File(dir, id + ".jpg");
        AtomicFile atomic = new AtomicFile(outFile);
        FileOutputStream fos = null;
        try {
            fos = atomic.startWrite();
            fos.write(jpeg);
            atomic.finishWrite(fos);
            if (!outFile.isFile() || outFile.length() != jpeg.length) {
                atomic.delete();
                return null;
            }
            return id;
        } catch (IOException | RuntimeException error) {
            if (fos != null) {
                atomic.failWrite(fos);
            }
            Log.w("NotificationGlass", "Failed saving theme wallpaper " + id, error);
            return null;
        }
    }

    static synchronized void discardSuperseded(Context context, String slot, String previousId) {
        if (previousId == null || !previousId.startsWith("theme_" + slot + "_")
                || previousId.equals(ThemePreferences.readPageCustomWallpaperId(context))
                || previousId.equals(ThemePreferences.readDesktopBgCustomId(context))) return;
        File old = imageFile(context, previousId);
        if (old != null && !old.delete()) Log.w("NotificationGlass", "Could not remove old " + slot + " wallpaper");
    }

    static int parseThemeId(String id) {
        if (id == null || !id.startsWith("theme_")) {
            return -1;
        }
        String[] parts = id.split("_");
        if (parts.length < 4) {
            return -1;
        }
        try {
            int parsed = Integer.parseInt(parts[2]);
            return parsed >= 0 ? parsed : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static String themeLabel(String id) {
        int themeId = parseThemeId(id);
        return themeId >= 0 ? "系统主题 #" + themeId : "未选择";
    }

    static Bitmap decodeBitmap(Context context, String id) {
        if (context == null || id == null || id.isEmpty()) {
            return null;
        }
        if ("io.github.themeenhancer".equals(context.getPackageName())) {
            File local = imageFile(context, id);
            if (local != null) {
                try (InputStream in = new FileInputStream(local)) {
                    return BitmapFactory.decodeStream(in);
                } catch (IOException | RuntimeException | OutOfMemoryError ignored) {
                }
            }
        }
        try (InputStream in = context.getContentResolver().openInputStream(imageUri(id))) {
            return in == null ? null : BitmapFactory.decodeStream(in);
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            Log.w("NotificationGlass", "Failed loading custom wallpaper " + id, error);
            return null;
        }
    }

    static Bitmap decodePreset(Context context, int preset, boolean landscape, boolean showPhone) {
        if (context == null || preset < 0 || preset >= PRESET_COUNT) {
            return null;
        }
        if (preset == 4 || preset == 5) {
            return ChibiWallpaperFollow.build(context, preset == 4 ? 1 : 2, landscape, showPhone);
        }
        String asset;
        if (landscape) {
            asset = showPhone ? LockWallpaper.LANDSCAPE_IMAGES[preset]
                    : LockWallpaper.LANDSCAPE_NO_PHONE[preset];
        } else {
            asset = showPhone ? null : LockWallpaper.PORTRAIT_NO_PHONE[preset];
        }
        if (asset != null) {
            try (InputStream in = ModuleAssets.open(context, asset)) {
                Bitmap decoded = BitmapFactory.decodeStream(in);
                if (decoded != null) {
                    return decoded;
                }
            } catch (Exception | OutOfMemoryError ignored) {
            }
        }
        if (showPhone && LockWallpaper.ARCHIVE.isFile()) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(LockWallpaper.ARCHIVE)) {
                java.util.zip.ZipEntry entry = zip.getEntry(LockWallpaper.IMAGES[preset]);
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Bitmap decoded = BitmapFactory.decodeStream(in);
                        if (decoded != null) {
                            return decoded;
                        }
                    }
                }
            } catch (IOException | RuntimeException | OutOfMemoryError ignored) {
            }
        }
        String fallbackAsset = landscape
                ? LockWallpaper.LANDSCAPE_NO_PHONE[preset]
                : LockWallpaper.PORTRAIT_NO_PHONE[preset];
        try (InputStream in = ModuleAssets.open(context, fallbackAsset)) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception | OutOfMemoryError ignored) {
            return null;
        }
    }
}
