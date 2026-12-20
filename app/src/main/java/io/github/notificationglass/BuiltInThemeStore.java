package io.github.notificationglass;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Set;

/**
 * Registry and extractor for built-in ColorOS .theme packages bundled inside the module APK.
 * Designed as an extensible list so additional themes can be added without changing UI wiring.
 */
final class BuiltInThemeStore {
    static final String THEME_STORE_PACKAGE = "com.heytap.themestore";
    static final String THEME_APPLY_SERVICE = "com.nearme.themespace.services.ThemeApplyService";
    static final String ACTION_APPLY_THEME = "com.nearme.themespace.applytheme";
    static final String EXTRA_THEME_PATH = "THEME_PATH";
    static final String EXTRA_ONLY_INSTALL = "ONLY_INSTALL_THEME";
    static final String ACTION_PREVIEW_THEME = "com.oplus.themestore.action.PREVIEW_THEME";
    static final String EXTRA_PREVIEW_THEME_PATH = "oplus_preview_theme_path";

    private static final String SUBDIR = "ThemeEnhancer";
    private static final int BUFFER_SIZE = 65536;

    record BuiltInTheme(
            String key,
            String name,
            String subtitle,
            String assetPath,
            String fileName,
            long expectedSize,
            Set<String> matchIds
    ) {
        boolean isActive() {
            if (!ThemePreferences.isCustomThemeApplied()) {
                return false;
            }
            String activeId = ThemePreferences.wallpaperThemeId();
            return activeId != null && matchIds.contains(activeId);
        }
    }

    static final List<BuiltInTheme> THEMES = List.of(
            new BuiltInTheme(
                    "reno17_lty",
                    "Reno17 洛天依",
                    "内置完整主题包 · 点击一键切换并自动锁定主题",
                    "themes/reno17-lty-v4.theme",
                    "Reno17-LTY-v4.theme",
                    92561315L,
                    ThemePreferences.CUSTOM_THEME_WHITELIST
            )
    );

    private BuiltInThemeStore() {}

    static File publicTargetFile(BuiltInTheme theme) {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return new File(new File(downloads, SUBDIR), theme.fileName());
    }

    static String ensureExtracted(Context context, BuiltInTheme theme) throws IOException {
        File direct = publicTargetFile(theme);
        if (direct.isFile() && direct.length() == theme.expectedSize()) {
            return direct.getAbsolutePath();
        }
        if (tryDirectExtract(context, theme, direct)) {
            return direct.getAbsolutePath();
        }
        return extractViaMediaStore(context, theme);
    }

    private static boolean tryDirectExtract(Context context, BuiltInTheme theme, File target) {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        File temp = new File(parent, "." + theme.fileName() + ".tmp");
        try (InputStream in = context.getAssets().open(theme.assetPath());
             OutputStream out = new FileOutputStream(temp)) {
            copyStream(in, out);
            out.flush();
            if (target.exists() && !target.delete()) {
                temp.delete();
                return false;
            }
            if (!temp.renameTo(target)) {
                temp.delete();
                return false;
            }
            return target.isFile() && target.length() == theme.expectedSize();
        } catch (IOException | SecurityException ignored) {
            temp.delete();
            return false;
        }
    }

    private static String extractViaMediaStore(Context context, BuiltInTheme theme) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String relPath = Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "/";
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;

        // Remove stale entries with the same display name and relative path owned by this app.
        try {
            resolver.delete(
                    collection,
                    MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?",
                    new String[]{theme.fileName(), relPath}
            );
        } catch (RuntimeException ignored) {
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, theme.fileName());
        values.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
        values.put(MediaStore.Downloads.RELATIVE_PATH, relPath);
        values.put(MediaStore.Downloads.IS_PENDING, 1);

        Uri uri = resolver.insert(collection, values);
        if (uri == null) {
            throw new IOException("无法创建下载目录主题文件");
        }
        try {
            try (InputStream in = context.getAssets().open(theme.assetPath());
                 OutputStream out = resolver.openOutputStream(uri, "w")) {
                if (out == null) {
                    throw new IOException("无法写入下载目录主题文件");
                }
                copyStream(in, out);
                out.flush();
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            resolver.update(uri, done, null, null);

            String resolved = queryDataPath(resolver, uri);
            if (resolved != null && !resolved.isEmpty()) {
                return resolved;
            }
            return publicTargetFile(theme).getAbsolutePath();
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(uri, null, null);
            } catch (RuntimeException ignored) {
            }
            if (error instanceof IOException io) {
                throw io;
            }
            throw new IOException("释放内置主题失败: " + error.getMessage(), error);
        }
    }

    private static String queryDataPath(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(
                uri, new String[]{MediaStore.Downloads.DATA}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }

    static Intent buildDirectApplyIntent(String themePath) {
        Intent intent = new Intent(ACTION_APPLY_THEME);
        intent.setClassName(THEME_STORE_PACKAGE, THEME_APPLY_SERVICE);
        intent.putExtra(EXTRA_THEME_PATH, themePath);
        intent.putExtra(EXTRA_ONLY_INSTALL, false);
        return intent;
    }

    static Intent buildPreviewIntent(String themePath) {
        Intent intent = new Intent(ACTION_PREVIEW_THEME);
        intent.putExtra(EXTRA_PREVIEW_THEME_PATH, themePath);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }
}
