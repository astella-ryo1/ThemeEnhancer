package io.github.notificationglass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

final class CustomWallpaperStore {
    static final String AUTHORITY = "io.github.themeenhancer.custom_wallpapers";
    static final String[] PRESET_TITLES = {
            "雪景", "极光", "紫境", "Q 版·雪景", "Q 版·极光", "Q 版·紫境"
    };
    static final int PRESET_COUNT = PRESET_TITLES.length;
    private static final String DIR_NAME = "custom_wallpapers";
    private static final String HOST_MIRROR_DIR = "ng_custom_wp";
    private static final int MAX_HOST_MIRROR_BYTES = 32 * 1024 * 1024;
    private static final int MAX_HOST_MIRROR_FILES = 4;
    private static final Object HOST_MIRROR_LOCK = new Object();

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
        Throwable loadError = null;
        try (InputStream in = context.getContentResolver().openInputStream(imageUri(id))) {
            if (in != null) {
                byte[] bytes = readBoundedBytes(in, MAX_HOST_MIRROR_BYTES);
                if (bytes != null && bytes.length > 0) {
                    Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (decoded != null) {
                        writeHostMirror(context, id, bytes);
                        return decoded;
                    }
                }
            }
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            loadError = error;
        }
        Bitmap cached = decodeHostMirror(context, id);
        if (cached != null) {
            Log.i("NotificationGlass", "Loaded custom wallpaper " + id + " from local host cache");
            return cached;
        }
        if (loadError != null) {
            Log.w("NotificationGlass", "Failed loading custom wallpaper " + id, loadError);
        }
        return null;
    }

    private static boolean isSafeId(String id) {
        return id != null && !id.isEmpty()
                && !id.contains("/") && !id.contains("\\") && !id.contains("..");
    }

    private static File hostMirrorDir(Context context) {
        File base = null;
        try {
            base = context.createDeviceProtectedStorageContext().getCacheDir();
        } catch (RuntimeException ignored) {
        }
        if (base == null) {
            try {
                base = context.getCacheDir();
            } catch (RuntimeException ignored) {
            }
        }
        return base == null ? null : new File(base, HOST_MIRROR_DIR);
    }

    private static File hostMirrorFile(Context context, String id) {
        if (context == null || !isSafeId(id)) {
            return null;
        }
        File dir = hostMirrorDir(context);
        return dir == null ? null : new File(dir, id + ".bin");
    }

    private static byte[] readBoundedBytes(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(32 * 1024);
        byte[] buffer = new byte[16 * 1024];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void writeHostMirror(Context context, String id, byte[] data) {
        if (context == null || data == null || data.length == 0 || !isSafeId(id)) {
            return;
        }
        synchronized (HOST_MIRROR_LOCK) {
            try {
                File dir = hostMirrorDir(context);
                if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
                    return;
                }
                File target = new File(dir, id + ".bin");
                AtomicFile atomic = new AtomicFile(target);
                FileOutputStream fos = null;
                try {
                    fos = atomic.startWrite();
                    fos.write(data);
                    atomic.finishWrite(fos);
                } catch (IOException | RuntimeException error) {
                    if (fos != null) {
                        atomic.failWrite(fos);
                    }
                    return;
                }
                File[] files = dir.listFiles((ignored, name) -> name.endsWith(".bin"));
                if (files != null && files.length > MAX_HOST_MIRROR_FILES) {
                    Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                    int removeCount = files.length - MAX_HOST_MIRROR_FILES;
                    for (File candidate : files) {
                        if (removeCount <= 0) {
                            break;
                        }
                        if (candidate.getName().equals(target.getName())) {
                            continue;
                        }
                        if (candidate.delete()) {
                            removeCount--;
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static Bitmap decodeHostMirror(Context context, String id) {
        synchronized (HOST_MIRROR_LOCK) {
            File file = hostMirrorFile(context, id);
            if (file == null || !file.isFile() || file.length() <= 0) {
                return null;
            }
            try (InputStream in = new FileInputStream(file)) {
                return BitmapFactory.decodeStream(in);
            } catch (IOException | RuntimeException | OutOfMemoryError ignored) {
                return null;
            }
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
        File wallpaperArchive = showPhone ? LockWallpaper.archive() : null;
        if (wallpaperArchive != null && wallpaperArchive.isFile()) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(wallpaperArchive)) {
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
