package io.github.notificationglass;

import android.content.pm.ApplicationInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

final class SystemUiCrashGuard {
    private static final String GUARD_FILE = "ng_sysui_boot_guard.txt";
    private static final String HOST_GUARD_PREFIX = "ng_host_boot_guard_";
    private static final long WINDOW_MS = 45_000L;
    private static final long HOST_WINDOW_MS = 60_000L;
    private static final long STABLE_MS = 20_000L;
    private static final int MAX_RAPID_STARTS = 3;
    private static volatile boolean hostStabilityHooked;

    private SystemUiCrashGuard() {
    }

    static boolean shouldTrip(LoadPackageParam param, String appClassName) {
        File guardFile = resolveGuardFile(param.appInfo);
        if (guardFile == null) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        int count = 0;
        long firstStartMs = now;
        String raw = readText(guardFile);
        if (raw != null) {
            String[] parts = raw.trim().split(",");
            if (parts.length == 2) {
                try {
                    int prevCount = Integer.parseInt(parts[0]);
                    long prevFirst = Long.parseLong(parts[1]);
                    if (prevCount > 0 && now >= prevFirst && (now - prevFirst) <= WINDOW_MS) {
                        count = prevCount;
                        firstStartMs = prevFirst;
                    }
                } catch (NumberFormatException ignored) {
                    // Corrupted sentinel; start fresh.
                }
            }
        }
        count++;
        writeText(guardFile, count + "," + firstStartMs);
        scheduleStabilityReset(param.classLoader, appClassName, guardFile, param.appInfo);
        long elapsedSec = Math.max(0L, (now - firstStartMs) / 1000L);
        if (count >= MAX_RAPID_STARTS) {
            String message = "SystemUI crash loop detected (" + count + " starts in "
                    + elapsedSec + "s); circuit breaker tripped, skipping visual hooks";
            XposedBridge.log("NotificationGlass: " + message);
            RuntimeLogStore.logSystemUi(param.appInfo, "CrashGuard", message);
            return true;
        }
        RuntimeLogStore.logSystemUi(param.appInfo, "CrashGuard",
                "SystemUI start #" + count + " (window " + elapsedSec + "s)");
        return false;
    }

    static boolean shouldTripHost(LoadPackageParam param) {
        if (param == null || param.appInfo == null || param.packageName == null
                || "android".equals(param.packageName)
                || ControlActivity.SYSTEM_UI.equals(param.packageName)
                || "io.github.themeenhancer".equals(param.packageName)) {
            return false;
        }
        String process = param.processName != null && !param.processName.isEmpty()
                ? param.processName : param.packageName;
        File guardFile = resolveHostGuardFile(param.appInfo, process);
        if (guardFile == null) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        int count = 0;
        long firstStartMs = now;
        String raw = readText(guardFile);
        if (raw != null) {
            String[] parts = raw.trim().split(",");
            if (parts.length == 2) {
                try {
                    int prevCount = Integer.parseInt(parts[0]);
                    long prevFirst = Long.parseLong(parts[1]);
                    if (prevCount > 0 && now >= prevFirst && (now - prevFirst) <= HOST_WINDOW_MS) {
                        count = prevCount;
                        firstStartMs = prevFirst;
                    }
                } catch (NumberFormatException ignored) {
                    // Corrupted sentinel; start fresh.
                }
            }
        }
        count++;
        writeText(guardFile, count + "," + firstStartMs);
        scheduleHostStabilityReset(guardFile, process);
        long elapsedSec = Math.max(0L, (now - firstStartMs) / 1000L);
        if (count >= MAX_RAPID_STARTS) {
            XposedBridge.log("NotificationGlass: Host crash/ANR loop detected for " + process
                    + " (" + count + " starts in " + elapsedSec
                    + "s); circuit breaker tripped, skipping all hooks");
            return true;
        }
        return false;
    }

    private static void scheduleHostStabilityReset(File guardFile, String process) {
        if (hostStabilityHooked) {
            return;
        }
        hostStabilityHooked = true;
        try {
            Method onCreate = android.app.Application.class.getDeclaredMethod("onCreate");
            XposedBridge.hookMethod(onCreate, new XC_MethodHook() {
                private boolean scheduled;

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable() || scheduled) {
                        return;
                    }
                    scheduled = true;
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (deleteAtomicFile(guardFile)) {
                            XposedBridge.log("NotificationGlass: " + process + " stable for "
                                    + (STABLE_MS / 1000L) + "s; host crash guard reset");
                        }
                    }, STABLE_MS);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    private static File resolveHostGuardFile(ApplicationInfo info, String process) {
        String dir = info.deviceProtectedDataDir;
        if (dir == null || dir.isEmpty()) {
            dir = info.dataDir;
        }
        if (dir == null || dir.isEmpty()) {
            return null;
        }
        File parent = new File(dir);
        if (!parent.isDirectory()) {
            return null;
        }
        String safe = process.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(parent, HOST_GUARD_PREFIX + safe + ".txt");
    }

    private static void scheduleStabilityReset(ClassLoader loader, String appClassName,
            File guardFile, ApplicationInfo appInfo) {
        try {
            Method onCreate = GlassModule.exact(GlassModule.load(loader, appClassName), "onCreate");
            XposedBridge.hookMethod(onCreate, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) {
                        return;
                    }
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (deleteAtomicFile(guardFile)) {
                            String message = "SystemUI stable for " + (STABLE_MS / 1000L)
                                    + "s; crash guard reset";
                            XposedBridge.log("NotificationGlass: " + message);
                            RuntimeLogStore.logSystemUi(appInfo, "CrashGuard", message);
                        }
                    }, STABLE_MS);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
            RuntimeLogStore.logSystemUiError(appInfo, "CrashGuard",
                    "Failed to hook SystemUI onCreate for stability timer", error);
        }
    }

    private static File resolveGuardFile(ApplicationInfo info) {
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
        return parent.isDirectory() ? new File(parent, GUARD_FILE) : null;
    }

    private static File atomicBackupFile(File file) {
        return new File(file.getPath() + ".bak");
    }

    private static File atomicNewFile(File file) {
        return new File(file.getPath() + ".new");
    }

    private static boolean atomicExists(File file) {
        return file.exists() || atomicBackupFile(file).exists() || atomicNewFile(file).exists();
    }

    private static boolean deleteAtomicFile(File file) {
        if (!atomicExists(file)) {
            return false;
        }
        new AtomicFile(file).delete();
        return !atomicExists(file);
    }

    private static String readText(File file) {
        if (!file.isFile() && !atomicBackupFile(file).isFile()) {
            return null;
        }
        AtomicFile atomic = new AtomicFile(file);
        try (FileInputStream in = atomic.openRead()) {
            byte[] buf = new byte[64];
            int total = 0;
            int n;
            while (total < buf.length && (n = in.read(buf, total, buf.length - total)) > 0) {
                total += n;
            }
            return total > 0 ? new String(buf, 0, total, StandardCharsets.UTF_8) : null;
        } catch (FileNotFoundException ignored) {
            return null;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static void writeText(File file, String value) {
        AtomicFile atomic = new AtomicFile(file);
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            out.write(value.getBytes(StandardCharsets.UTF_8));
            out.flush();
            atomic.finishWrite(out);
            out = null;
        } catch (IOException | RuntimeException ignored) {
            if (out != null) {
                atomic.failWrite(out);
            }
            // Never block SystemUI startup on sentinel I/O failure.
        }
    }
}
