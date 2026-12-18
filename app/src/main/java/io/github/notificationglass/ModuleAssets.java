package io.github.notificationglass;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-Android module asset loader with zero Xposed class dependencies so
 * app-process UI activities (e.g. ControlActivity) can safely load module
 * assets via LockWallpaper / ChibiWallpaperFollow without loading GlassModule.
 */
final class ModuleAssets {
    private static final String MODULE_PACKAGE = "io.github.themeenhancer";
    static volatile String modulePath;

    private ModuleAssets() {
    }

    static InputStream open(Context context, String name)
            throws PackageManager.NameNotFoundException, IOException {
        if (context != null && MODULE_PACKAGE.equals(context.getPackageName())) {
            return context.getAssets().open(name);
        }
        InputStream packaged = ModuleAssets.class.getResourceAsStream("/assets/" + name);
        if (packaged != null) {
            return packaged;
        }
        String apkPath = modulePath;
        if (apkPath != null) {
            try {
                InputStream in = openZipAsset(apkPath, name);
                if (in != null) {
                    return in;
                }
            } catch (IOException | RuntimeException ignored) {
                // Stale cached APK path after pm install -r; fall back to current package APK.
            }
        }
        if (context == null) {
            throw new IOException("Module asset unavailable: " + name);
        }
        try {
            String currentApk = context.getPackageManager()
                    .getApplicationInfo(MODULE_PACKAGE, 0).sourceDir;
            if (currentApk != null && !currentApk.equals(apkPath)) {
                InputStream in = openZipAsset(currentApk, name);
                if (in != null) {
                    modulePath = currentApk;
                    return in;
                }
            }
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException ignored) {
            // Fall through to createPackageContext asset fallback.
        }
        return context.createPackageContext(MODULE_PACKAGE, 0).getAssets().open(name);
    }

    private static InputStream openZipAsset(String apkPath, String name) throws IOException {
        ZipFile zip = new ZipFile(apkPath);
        try {
            ZipEntry entry = zip.getEntry("assets/" + name);
            if (entry != null) {
                return new FilterInputStream(zip.getInputStream(entry)) {
                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            zip.close();
                        }
                    }
                };
            }
            zip.close();
            return null;
        } catch (IOException | RuntimeException error) {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
            throw error;
        }
    }
}
