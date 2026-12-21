package io.github.notificationglass;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class RuntimeLogStore {
    static final String SYSTEM_UI_LOG_FILE = "ng_runtime.log";
    static final String APP_LOG_FILE = "ng_app_runtime.log";
    private static final int MAX_BYTES = 128 * 1024;
    private static final int KEEP_BYTES = 80 * 1024;
    private static final Object LOCK = new Object();

    private RuntimeLogStore() {
    }

    static void logSystemUi(ApplicationInfo info, String tag, String message) {
        File file = resolveSystemUiLogFile(info);
        if (file != null) {
            appendLine(file, tag, message);
        }
    }

    static void logSystemUiError(ApplicationInfo info, String tag, String message, Throwable error) {
        String detail = message;
        if (error != null) {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            String trace = sw.toString();
            if (trace.length() > 1600) {
                trace = trace.substring(0, 1600) + "...";
            }
            detail = message + "\n" + trace.trim();
        }
        logSystemUi(info, tag, detail);
    }

    static void logApp(Context context, String tag, String message) {
        if (context == null) {
            return;
        }
        File dir = context.getFilesDir();
        if (dir != null && (dir.isDirectory() || dir.mkdirs())) {
            appendLine(new File(dir, APP_LOG_FILE), tag, message);
        }
    }

    static String readAppLog(Context context) {
        if (context == null) {
            return "";
        }
        File dir = context.getFilesDir();
        if (dir == null) {
            return "";
        }
        File file = new File(dir, APP_LOG_FILE);
        return readFileUtf8(file);
    }

    static void clearAppLog(Context context) {
        if (context == null) {
            return;
        }
        File dir = context.getFilesDir();
        if (dir == null) {
            return;
        }
        synchronized (LOCK) {
            File file = new File(dir, APP_LOG_FILE);
            if (file.exists()) {
                file.delete();
            }
        }
    }

    static File resolveSystemUiLogFile(ApplicationInfo info) {
        if (info == null) {
            return null;
        }
        String dir = info.deviceProtectedDataDir;
        if (dir == null || dir.isEmpty()) {
            dir = info.dataDir;
        }
        if (dir == null || dir.isEmpty()) {
            return null;
        }
        File parent = new File(dir);
        return parent.isDirectory() ? new File(parent, SYSTEM_UI_LOG_FILE) : null;
    }

    private static void appendLine(File file, String tag, String message) {
        if (file == null) {
            return;
        }
        File parent = file.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            return;
        }
        String timestamp = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        String entry = timestamp + " [" + tag + "] " + (message == null ? "" : message) + "\n";
        synchronized (LOCK) {
            try {
                if (file.exists() && file.length() > MAX_BYTES) {
                    trimFile(file);
                }
                try (FileOutputStream out = new FileOutputStream(file, true)) {
                    out.write(entry.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            } catch (IOException | RuntimeException ignored) {
                // Never interfere with host process execution.
            }
        }
    }

    private static void trimFile(File file) {
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory()) {
            return;
        }
        File temp = new File(parent, "." + file.getName() + ".tmp");
        boolean replaced = false;
        try {
            byte[] all = readBytes(file);
            if (all.length <= KEEP_BYTES) {
                return;
            }
            int start = all.length - KEEP_BYTES;
            while (start < all.length && all[start] != '\n') {
                start++;
            }
            if (start < all.length - 1) {
                start++;
            } else {
                start = all.length - KEEP_BYTES;
                int utf8Start = start;
                while (utf8Start < all.length && (all[utf8Start] & 0xC0) == 0x80) {
                    utf8Start++;
                }
                if (utf8Start < all.length) {
                    start = utf8Start;
                }
            }
            int remaining = all.length - start;
            if (remaining <= 0) {
                return;
            }
            try (FileOutputStream out = new FileOutputStream(temp, false)) {
                out.write(all, start, remaining);
                out.flush();
                try {
                    out.getFD().sync();
                } catch (IOException ignored) {
                }
            }
            if (temp.isFile() && temp.length() > 0L) {
                replaced = temp.renameTo(file);
            }
        } catch (IOException | RuntimeException ignored) {
        } finally {
            if (!replaced && temp.exists()) {
                temp.delete();
            }
        }
    }

    private static String readFileUtf8(File file) {
        if (!file.isFile()) {
            return "";
        }
        synchronized (LOCK) {
            try {
                return new String(readBytes(file), StandardCharsets.UTF_8).trim();
            } catch (IOException | RuntimeException ignored) {
                return "";
            }
        }
    }

    private static byte[] readBytes(File file) throws IOException {
        long len = file.length();
        if (len <= 0L) {
            return new byte[0];
        }
        int limit = MAX_BYTES + 4096;
        try (FileInputStream in = new FileInputStream(file)) {
            if (len > limit) {
                long toSkip = len - limit;
                long skipped = 0L;
                while (skipped < toSkip) {
                    long s = in.skip(toSkip - skipped);
                    if (s <= 0L) {
                        if (in.read() < 0) {
                            break;
                        }
                        skipped++;
                    } else {
                        skipped += s;
                    }
                }
            }
            return in.readNBytes(limit);
        }
    }
}
