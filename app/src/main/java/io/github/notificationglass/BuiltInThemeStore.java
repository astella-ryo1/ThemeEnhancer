package io.github.notificationglass;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Local ColorOS .theme package store backed by the public Downloads/ThemeEnhancer directory.
 * Automatically discovers existing .theme files in Downloads/ThemeEnhancer (and its custom/
 * subfolder) and supports manual import via the system file picker.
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
    private static final String PREF_CUSTOM_THEMES_JSON = "custom_themes_json";
    private static final int BUFFER_SIZE = 65536;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "<UUID>\\s*([^<\\s]+)\\s*</UUID>", Pattern.CASE_INSENSITIVE);

    record CustomTheme(
            String id,
            String name,
            String fileName,
            String path,
            long size,
            String uuid
    ) {
        boolean isAdapted() {
            return uuid != null && !uuid.isEmpty()
                    && ThemePreferences.CUSTOM_THEME_WHITELIST.contains(uuid);
        }
    }

    private BuiltInThemeStore() {}

    static File downloadsThemeDir() {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return new File(downloads, SUBDIR);
    }

    static File downloadsCustomThemeDir() {
        return new File(downloadsThemeDir(), "custom");
    }

    static String readThemeUuid(File file) {
        if (file == null || !file.isFile() || file.length() <= 0) {
            return "";
        }
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry("themeInfo.xml");
            if (entry == null) {
                return "";
            }
            try (InputStream in = zip.getInputStream(entry)) {
                byte[] buf = new byte[8192];
                int total = 0;
                int n;
                StringBuilder sb = new StringBuilder();
                while ((n = in.read(buf)) != -1 && total < 32768) {
                    sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
                    total += n;
                }
                Matcher m = UUID_PATTERN.matcher(sb.toString());
                if (m.find()) {
                    String found = m.group(1);
                    return found == null ? "" : found.trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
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

    static String resolveDisplayName(Context context, Uri uri) {
        if (uri == null) {
            return "";
        }
        try (Cursor cursor = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) {
                    return name.trim();
                }
            }
        } catch (RuntimeException ignored) {
        }
        String last = uri.getLastPathSegment();
        if (last == null) {
            return "";
        }
        int slash = last.lastIndexOf('/');
        return (slash >= 0 ? last.substring(slash + 1) : last).trim();
    }

    static String copyCustomThemeFromUri(Context context, Uri sourceUri, String rawDisplayName) throws IOException {
        String safeName = sanitizeThemeFileName(rawDisplayName);
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File customDir = new File(new File(downloads, SUBDIR), "custom");
        File direct = new File(customDir, safeName);
        if (tryDirectCopyFromUri(context, sourceUri, direct)) {
            return direct.getAbsolutePath();
        }
        return copyFromUriViaMediaStore(context, sourceUri, safeName);
    }

    private static String sanitizeThemeFileName(String rawName) {
        String cleaned = rawName == null ? "" : rawName.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (cleaned.isEmpty()) {
            return "custom.theme";
        }
        if (!cleaned.toLowerCase(java.util.Locale.ROOT).endsWith(".theme")) {
            cleaned += ".theme";
        }
        return cleaned;
    }

    private static boolean tryDirectCopyFromUri(Context context, Uri sourceUri, File target) {
        File parent = target.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            return false;
        }
        File temp = new File(parent, "." + target.getName() + ".tmp");
        File backup = new File(parent, "." + target.getName() + ".bak");
        boolean backedUp = false;
        boolean replaced = false;
        try {
            try (InputStream in = context.getContentResolver().openInputStream(sourceUri)) {
                if (in == null) {
                    return false;
                }
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    copyStream(in, out);
                    out.flush();
                    try {
                        out.getFD().sync();
                    } catch (IOException ignored) {
                    }
                }
            }
            if (!temp.isFile() || temp.length() <= 0) {
                return false;
            }
            if (temp.renameTo(target)) {
                replaced = target.isFile() && target.length() > 0;
                return replaced;
            }
            if (!target.exists()) {
                return false;
            }
            if (backup.exists() && !backup.delete()) {
                return false;
            }
            if (!target.renameTo(backup)) {
                return false;
            }
            backedUp = true;
            if (temp.renameTo(target)) {
                replaced = target.isFile() && target.length() > 0;
                if (replaced) {
                    backedUp = false;
                    backup.delete();
                    return true;
                }
                if (target.exists()) {
                    target.delete();
                }
            }
            if (!target.exists() && backup.exists()) {
                backup.renameTo(target);
                backedUp = false;
            }
            return false;
        } catch (IOException | SecurityException ignored) {
            return false;
        } finally {
            if (backedUp && !replaced && !target.exists() && backup.exists()) {
                backup.renameTo(target);
            }
            if (!replaced && temp.exists()) {
                temp.delete();
            }
        }
    }

    private static String copyFromUriViaMediaStore(Context context, Uri sourceUri, String fileName) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String relPath = Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "/custom/";
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        try {
            resolver.delete(
                    collection,
                    MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?",
                    new String[]{fileName, relPath}
            );
        } catch (RuntimeException ignored) {
        }
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
        values.put(MediaStore.Downloads.RELATIVE_PATH, relPath);
        values.put(MediaStore.Downloads.IS_PENDING, 1);

        Uri uri = resolver.insert(collection, values);
        if (uri == null) {
            throw new IOException("无法创建下载目录自定义主题文件");
        }
        try {
            try (InputStream in = resolver.openInputStream(sourceUri);
                 OutputStream out = resolver.openOutputStream(uri, "w")) {
                if (in == null || out == null) {
                    throw new IOException("无法读取或写入自定义主题文件");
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
            File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            return new File(new File(new File(downloads, SUBDIR), "custom"), fileName).getAbsolutePath();
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(uri, null, null);
            } catch (RuntimeException ignored) {
            }
            if (error instanceof IOException io) {
                throw io;
            }
            throw new IOException("复制自定义主题失败: " + error.getMessage(), error);
        }
    }

    static String readCurrentCustomThemePath() {
        File config = new File("/data/theme/config");
        if (!config.isFile() || config.length() <= 0) {
            return "";
        }
        try {
            JSONObject data = new JSONObject(new String(
                    Files.readAllBytes(config.toPath()), StandardCharsets.UTF_8));
            String path = data.optString("customThemePath", "").trim();
            return path.isEmpty() ? "" : path;
        } catch (Throwable ignored) {
            return "";
        }
    }

    static List<CustomTheme> listCustomThemes(SharedPreferences prefs) {
        List<CustomTheme> result = new ArrayList<>();
        if (prefs == null) {
            return result;
        }
        String raw = prefs.getString(PREF_CUSTOM_THEMES_JSON, "");
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String path = obj.optString("path", "").trim();
                String fileName = obj.optString("fileName", "").trim();
                String name = obj.optString("name", "").trim();
                if (path.isEmpty() || fileName.isEmpty()) {
                    continue;
                }
                if (name.isEmpty()) {
                    name = stripThemeExtension(fileName);
                }
                String id = obj.optString("id", fileName.toLowerCase(Locale.ROOT));
                long size = obj.optLong("size", 0L);
                String uuid = obj.optString("uuid", "").trim();
                File file = new File(path);
                if (file.isFile() && file.length() > 0) {
                    size = file.length();
                }
                result.add(new CustomTheme(id, name, fileName, path, size, uuid));
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    static List<CustomTheme> syncThemesFromDownloads(Context context, SharedPreferences prefs) {
        List<CustomTheme> existing = listCustomThemes(prefs);
        Map<String, CustomTheme> byKey = new LinkedHashMap<>();
        boolean changed = false;

        for (CustomTheme item : existing) {
            File file = new File(item.path());
            if (!file.isFile() || file.length() <= 0) {
                changed = true;
                continue;
            }
            String uuid = item.uuid();
            if (uuid == null || uuid.isEmpty()) {
                uuid = readThemeUuid(file);
                if (!uuid.isEmpty()) {
                    changed = true;
                }
            }
            long size = file.length();
            if (size != item.size()) {
                changed = true;
            }
            CustomTheme updated = new CustomTheme(item.id(), item.name(), item.fileName(),
                    file.getAbsolutePath(), size, uuid);
            byKey.put(item.fileName().toLowerCase(Locale.ROOT), updated);
        }

        List<File> discovered = new ArrayList<>();
        collectThemeFiles(downloadsThemeDir(), discovered);
        collectThemeFiles(downloadsCustomThemeDir(), discovered);
        if (context != null) {
            collectMediaStoreThemeFiles(context, discovered);
        }

        for (File file : discovered) {
            if (!file.isFile() || file.length() <= 0) {
                continue;
            }
            String fileName = file.getName();
            String key = fileName.toLowerCase(Locale.ROOT);
            if (byKey.containsKey(key)) {
                continue;
            }
            String displayName = stripThemeExtension(fileName);
            String uuid = readThemeUuid(file);
            byKey.put(key, new CustomTheme(key, displayName, fileName,
                    file.getAbsolutePath(), file.length(), uuid));
            changed = true;
        }

        List<CustomTheme> merged = new ArrayList<>(byKey.values());
        merged.sort(Comparator
                .comparing((CustomTheme t) -> !t.isAdapted())
                .thenComparing(t -> t.name().toLowerCase(Locale.ROOT)));
        if (changed && prefs != null) {
            saveCustomThemes(prefs, merged);
        }
        return merged;
    }

    private static void collectThemeFiles(File dir, List<File> out) {
        if (dir == null || !dir.isDirectory()) {
            return;
        }
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f != null && f.isFile() && f.length() > 0) {
                String name = f.getName();
                if (!name.startsWith(".") && name.toLowerCase(Locale.ROOT).endsWith(".theme")) {
                    out.add(f);
                }
            }
        }
    }

    private static void collectMediaStoreThemeFiles(Context context, List<File> out) {
        try (Cursor cursor = context.getContentResolver().query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Downloads.DATA, MediaStore.Downloads.DISPLAY_NAME},
                MediaStore.Downloads.RELATIVE_PATH + " LIKE ? AND " + MediaStore.Downloads.DISPLAY_NAME + " LIKE ?",
                new String[]{Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "%", "%.theme"},
                null)) {
            if (cursor == null) {
                return;
            }
            while (cursor.moveToNext()) {
                String dataPath = cursor.getString(0);
                if (dataPath != null && !dataPath.isEmpty()) {
                    File f = new File(dataPath);
                    if (f.isFile() && f.length() > 0 && !f.getName().startsWith(".")) {
                        out.add(f);
                    }
                }
            }
        } catch (RuntimeException ignored) {
        }
    }

    private static void saveCustomThemes(SharedPreferences prefs, List<CustomTheme> themes) {
        if (prefs == null) {
            return;
        }
        JSONArray array = new JSONArray();
        for (CustomTheme theme : themes) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", theme.id());
                obj.put("name", theme.name());
                obj.put("fileName", theme.fileName());
                obj.put("path", theme.path());
                obj.put("size", theme.size());
                obj.put("uuid", theme.uuid() == null ? "" : theme.uuid());
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString(PREF_CUSTOM_THEMES_JSON, array.toString()).apply();
    }

    static CustomTheme addCustomTheme(Context context, SharedPreferences prefs, Uri sourceUri,
            String rawDisplayName) throws IOException {
        String safeName = sanitizeThemeFileName(rawDisplayName);
        String copiedPath = copyCustomThemeFromUri(context, sourceUri, safeName);
        File file = new File(copiedPath);
        long size = file.isFile() ? file.length() : 0L;
        String uuid = readThemeUuid(file);
        String displayTitle = stripThemeExtension(safeName);
        CustomTheme added = new CustomTheme(safeName.toLowerCase(Locale.ROOT), displayTitle,
                safeName, copiedPath, size, uuid);
        List<CustomTheme> current = syncThemesFromDownloads(context, prefs);
        List<CustomTheme> updated = new ArrayList<>();
        for (CustomTheme existing : current) {
            if (!existing.id().equals(added.id()) && !existing.path().equals(added.path())) {
                updated.add(existing);
            }
        }
        updated.add(added);
        updated.sort(Comparator
                .comparing((CustomTheme t) -> !t.isAdapted())
                .thenComparing(t -> t.name().toLowerCase(Locale.ROOT)));
        saveCustomThemes(prefs, updated);
        return added;
    }

    static boolean removeCustomTheme(Context context, SharedPreferences prefs, CustomTheme target) {
        if (target == null) {
            return false;
        }
        List<CustomTheme> current = listCustomThemes(prefs);
        List<CustomTheme> updated = new ArrayList<>();
        boolean removed = false;
        for (CustomTheme item : current) {
            if (item.id().equals(target.id()) || item.path().equals(target.path())) {
                removed = true;
            } else {
                updated.add(item);
            }
        }
        if (removed) {
            saveCustomThemes(prefs, updated);
        }
        try {
            File file = new File(target.path());
            if (file.exists()) {
                file.delete();
            }
        } catch (RuntimeException ignored) {
        }
        String[] relPaths = {
                Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "/custom/",
                Environment.DIRECTORY_DOWNLOADS + "/" + SUBDIR + "/"
        };
        for (String relPath : relPaths) {
            try {
                context.getContentResolver().delete(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?",
                        new String[]{target.fileName(), relPath}
                );
            } catch (RuntimeException ignored) {
            }
        }
        return removed;
    }

    static String stripThemeExtension(String fileName) {
        if (fileName == null) {
            return "";
        }
        String trimmed = fileName.trim();
        if (trimmed.toLowerCase(Locale.ROOT).endsWith(".theme")) {
            return trimmed.substring(0, trimmed.length() - 6);
        }
        return trimmed;
    }

    static boolean isManagedThemePath(SharedPreferences prefs, String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        String rootPrefix = downloadsThemeDir().getAbsolutePath();
        if (path.startsWith(rootPrefix + "/")) {
            return true;
        }
        for (CustomTheme theme : listCustomThemes(prefs)) {
            if (path.equals(theme.path())) {
                return true;
            }
        }
        return false;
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
