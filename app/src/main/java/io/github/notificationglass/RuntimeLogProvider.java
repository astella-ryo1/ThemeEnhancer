package io.github.notificationglass;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class RuntimeLogProvider extends ContentProvider {
    static final String AUTHORITY = "io.github.themeenhancer.runtime_logs";
    private static final String SHARED_DIR = "shared_logs";
    private static final String[] DEFAULT_PROJECTION = {
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE
    };

    static Uri writeShareFile(Context context, String fileName, String content) throws IOException {
        File dir = new File(context.getCacheDir(), SHARED_DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("无法创建日志缓存目录");
        }
        File[] existing = dir.listFiles();
        if (existing != null) {
            for (File old : existing) {
                if (old.isFile()) {
                    old.delete();
                }
            }
        }
        File target = new File(dir, sanitizeName(fileName));
        try (FileOutputStream out = new FileOutputStream(target, false)) {
            out.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(target.getName())
                .build();
    }

    private static String sanitizeName(String name) {
        if (name == null || name.isBlank()) {
            return "notification-glass-log.txt";
        }
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return clean.isEmpty() ? "notification-glass-log.txt" : clean;
    }

    private File resolveFile(Uri uri) throws FileNotFoundException {
        Context context = getContext();
        if (context == null || uri == null) {
            throw new FileNotFoundException("Invalid log URI");
        }
        String segment = uri.getLastPathSegment();
        if (segment == null || segment.isEmpty() || segment.contains("/") || segment.contains("..")) {
            throw new FileNotFoundException("Invalid log filename");
        }
        File dir = new File(context.getCacheDir(), SHARED_DIR);
        File file = new File(dir, segment);
        if (!file.isFile()) {
            throw new FileNotFoundException("Log file not found");
        }
        return file;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = resolveFile(uri);
        } catch (FileNotFoundException missing) {
            return new MatrixCursor(DEFAULT_PROJECTION);
        }
        String[] cols = (projection == null || projection.length == 0) ? DEFAULT_PROJECTION : projection;
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = file.getName();
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = file.length();
            } else {
                row[i] = null;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !mode.contains("r")) {
            throw new SecurityException("Read-only log provider");
        }
        return ParcelFileDescriptor.open(resolveFile(uri), ParcelFileDescriptor.MODE_READ_ONLY);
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
