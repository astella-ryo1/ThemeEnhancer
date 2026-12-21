package io.github.notificationglass;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class CustomWallpaperProvider extends ContentProvider {
    private static final int MAX_CACHE_FILES = 16;
    private static final long MAX_CACHE_BYTES = 16L * 1024L * 1024L;
    @Override
    public boolean onCreate() {
        return true;
    }

    private void requireAuthorizedReader() {
        Context context = getContext();
        if (context == null) {
            throw new SecurityException("CustomWallpaperProvider unavailable");
        }
        int uid = Binder.getCallingUid();
        ApplicationInfo appInfo = context.getApplicationInfo();
        PackageManager pm = context.getPackageManager();
        if (appInfo == null || pm == null) {
            throw new SecurityException("CustomWallpaperProvider unavailable");
        }
        if (uid == appInfo.uid || uid == Process.SYSTEM_UID) {
            return;
        }

        String[] uidPackages = pm.getPackagesForUid(uid);
        String caller = getCallingPackage();
        if (uidPackages != null) {
            for (String pkg : uidPackages) {
                if (isAuthorizedPackage(pkg) && (caller == null || caller.equals(pkg))) {
                    return;
                }
            }
        }
        if (caller != null && isAuthorizedPackage(caller)) {
            try {
                if (pm.getPackageUid(caller, 0) == uid) {
                    return;
                }
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        throw new SecurityException("Unauthorized custom wallpaper reader: " + caller);
    }

    private static boolean isAuthorizedPackage(String pkg) {
        return pkg != null && (ThemePreferences.modificationScopeIndex(pkg) >= 0
                || DesktopWallpaperArt.PACKAGE.equals(pkg)
                || SubSettingsBackgrounds.supports(pkg));
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        requireAuthorizedReader();
        if (uri == null || (mode != null && !"r".equals(mode))) {
            throw new FileNotFoundException("Invalid mode or uri");
        }
        List<String> segments = uri.getPathSegments();
        if (segments == null || segments.isEmpty()) {
            throw new FileNotFoundException("Invalid custom wallpaper uri");
        }
        Context context = getContext();
        if (context == null) {
            throw new FileNotFoundException("CustomWallpaperProvider unavailable");
        }
        if (segments.size() == 2 && "image".equals(segments.get(0))) {
            File file = CustomWallpaperStore.imageFile(context, segments.get(1));
            if (file == null || !file.isFile()) {
                throw new FileNotFoundException("Custom wallpaper not found");
            }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        if (segments.size() == 3 && "desktop_preset".equals(segments.get(0))) {
            int presetIndex;
            try {
                presetIndex = Integer.parseInt(segments.get(1));
            } catch (NumberFormatException error) {
                throw new FileNotFoundException("Invalid preset index");
            }
            boolean phoneArt = "1".equals(segments.get(2));
            File cached = ensureRenderedPreset(context, presetIndex, phoneArt);
            if (cached == null || !cached.isFile()) {
                throw new FileNotFoundException("Preset wallpaper unavailable");
            }
            return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        if (segments.size() == 2 && "desktop_color".equals(segments.get(0))) {
            int color;
            try {
                color = (int) Long.parseLong(segments.get(1), 16);
            } catch (NumberFormatException error) {
                throw new FileNotFoundException("Invalid color");
            }
            File cached = ensureRenderedColor(context, color | 0xff000000);
            if (cached == null || !cached.isFile()) {
                throw new FileNotFoundException("Color wallpaper unavailable");
            }
            return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        throw new FileNotFoundException("Invalid custom wallpaper uri");
    }

    private static synchronized File ensureRenderedPreset(Context context, int presetIndex, boolean phoneArt) {
        if (context == null) {
            return null;
        }
        File dir = new File(context.createDeviceProtectedStorageContext().getCacheDir(), "desktop_wp_cache");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return null;
        }
        File out = new File(dir, "preset_" + presetIndex + "_" + (phoneArt ? "1" : "0") + ".jpg");
        if (out.isFile() && out.length() > 0) {
            out.setLastModified(System.currentTimeMillis());
            return out;
        }
        Bitmap bmp = CustomWallpaperStore.decodePreset(context, presetIndex, false, phoneArt);
        if (bmp == null || bmp.isRecycled()) {
            return null;
        }
        try {
            File written = writeJpegAtomically(out, bmp);
            if (written != null) {
                trimCache(dir, written);
            }
            return written;
        } finally {
            if (!bmp.isRecycled()) {
                bmp.recycle();
            }
        }
    }

    private static synchronized File ensureRenderedColor(Context context, int argb) {
        if (context == null) {
            return null;
        }
        File dir = new File(context.createDeviceProtectedStorageContext().getCacheDir(), "desktop_wp_cache");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return null;
        }
        File out = new File(dir, "color_" + Integer.toHexString(argb) + ".jpg");
        if (out.isFile() && out.length() > 0) {
            out.setLastModified(System.currentTimeMillis());
            return out;
        }
        Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(argb);
        try {
            File written = writeJpegAtomically(out, bmp);
            if (written != null) {
                trimCache(dir, written);
            }
            return written;
        } finally {
            if (!bmp.isRecycled()) {
                bmp.recycle();
            }
        }
    }

    private static void trimCache(File dir, File keep) {
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            return;
        }
        int count = 0;
        long totalBytes = 0L;
        for (File file : files) {
            if (file.isFile()) {
                count++;
                totalBytes += file.length();
            }
        }
        if (count <= MAX_CACHE_FILES && totalBytes <= MAX_CACHE_BYTES) {
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        String keepPath = keep != null ? keep.getAbsolutePath() : null;
        for (File file : files) {
            if (count <= MAX_CACHE_FILES && totalBytes <= MAX_CACHE_BYTES) {
                break;
            }
            if (!file.isFile() || (keepPath != null && keepPath.equals(file.getAbsolutePath()))) {
                continue;
            }
            long size = file.length();
            if (file.delete()) {
                count--;
                totalBytes -= size;
            }
        }
    }

    private static File writeJpegAtomically(File target, Bitmap bitmap) {
        AtomicFile atomic = new AtomicFile(target);
        FileOutputStream fos = null;
        try {
            fos = atomic.startWrite();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)) {
                atomic.failWrite(fos);
                return null;
            }
            atomic.finishWrite(fos);
            return target.isFile() && target.length() > 0 ? target : null;
        } catch (IOException | RuntimeException error) {
            if (fos != null) {
                atomic.failWrite(fos);
            }
            return null;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return "image/*";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
