package io.github.notificationglass;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class RuntimeLogCollector {
    private static final int MAX_LOGCAT_LINES = 260;

    private RuntimeLogCollector() {
    }

    static Snapshot collect(Context context, String versionLabel, String frameworkStatus) {
        StringBuilder out = new StringBuilder(16 * 1024);
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        DeviceStatus.Device device = DeviceStatus.read();
        String rootStatus = DeviceStatus.checkRoot();
        boolean hasRoot = rootStatus.startsWith("Root 已授权");

        out.append("================ 运行环境 ================\n");
        out.append("生成时间: ").append(now).append('\n');
        out.append("模块版本: ").append(versionLabel).append('\n');
        out.append("框架状态: ").append(frameworkStatus == null || frameworkStatus.isBlank() ? "未知" : frameworkStatus).append('\n');
        out.append("Root 状态: ").append(rootStatus).append('\n');
        out.append("设备型号: ").append(device.model()).append('\n');
        out.append("系统版本: ").append(device.version()).append('\n');
        out.append("编译版本: ").append(device.build()).append(" (").append(Build.DISPLAY).append(")\n");

        if (hasRoot) {
            String guardState = readSystemUiFile("ng_sysui_boot_guard.txt");
            out.append("崩溃熔断状态: ")
                    .append(guardState.isBlank() ? "正常（无异常重启记录）" : "记录=" + guardState)
                    .append('\n');
        } else {
            out.append("崩溃熔断状态: 需 Root 权限读取 SystemUI 目录\n");
        }

        out.append("\n================ 模块运行日志（SystemUI） ================\n");
        boolean hasSystemUiLog = false;
        if (hasRoot) {
            String sysUiLog = readSystemUiFile(RuntimeLogStore.SYSTEM_UI_LOG_FILE);
            if (!sysUiLog.isBlank()) {
                hasSystemUiLog = true;
                out.append(sysUiLog).append('\n');
            } else {
                out.append("（暂无 SystemUI 模块日志，重启系统界面后会开始记录）\n");
            }
        } else {
            out.append("（未授权 Root，无法读取 SystemUI 私有目录中的模块日志）\n");
        }

        out.append("\n================ 模块运行日志（控制页） ================\n");
        String appLog = RuntimeLogStore.readAppLog(context);
        if (!appLog.isBlank()) {
            out.append(appLog).append('\n');
        } else {
            out.append("（暂无控制页记录）\n");
        }

        out.append("\n================ 系统 Logcat（模块与 SystemUI） ================\n");
        LogcatResult logcat = readLogcat(hasRoot);
        if (!logcat.text.isBlank()) {
            out.append(logcat.text).append('\n');
        } else {
            out.append("（未抓取到匹配的 logcat 记录）\n");
        }

        String fullText = out.toString().trim();
        int lineCount = countLines(fullText);
        String summary = "共 " + lineCount + " 行 · "
                + (hasRoot ? "已抓取模块日志与系统 logcat" : "无 Root，仅含应用日志与本进程 logcat")
                + (hasSystemUiLog ? "" : "")
                + (logcat.matchedCount > 0 ? "（logcat " + logcat.matchedCount + " 条）" : "");
        return new Snapshot(fullText, summary, lineCount);
    }

    static void clearLogs(Context context) {
        RuntimeLogStore.clearAppLog(context);
        runCommand(3, "su", "-c",
                "rm -f /data/user_de/0/com.android.systemui/" + RuntimeLogStore.SYSTEM_UI_LOG_FILE
                        + " /data/data/com.android.systemui/" + RuntimeLogStore.SYSTEM_UI_LOG_FILE);
    }

    private static String readSystemUiFile(String fileName) {
        String cmd = "if [ -f /data/user_de/0/com.android.systemui/" + fileName + " ]; then "
                + "tail -n 200 /data/user_de/0/com.android.systemui/" + fileName + "; "
                + "elif [ -f /data/data/com.android.systemui/" + fileName + " ]; then "
                + "tail -n 200 /data/data/com.android.systemui/" + fileName + "; fi";
        return runCommand(4, "su", "-c", cmd).trim();
    }

    private static LogcatResult readLogcat(boolean hasRoot) {
        String raw = hasRoot
                ? runCommand(6, "su", "-c", "logcat -d -v time -t 1500")
                : runCommand(4, "/system/bin/logcat", "-d", "-v", "time", "-t", "400");
        if (raw.isBlank()) {
            return new LogcatResult("", 0);
        }
        ArrayDeque<String> matched = new ArrayDeque<>(MAX_LOGCAT_LINES + 1);
        String[] lines = raw.split("\\r?\\n");
        for (String line : lines) {
            if (isRelevantLogcatLine(line)) {
                if (matched.size() >= MAX_LOGCAT_LINES) {
                    matched.removeFirst();
                }
                matched.addLast(line);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String line : matched) {
            sb.append(line).append('\n');
        }
        return new LogcatResult(sb.toString().trim(), matched.size());
    }

    private static boolean isRelevantLogcatLine(String line) {
        if (line == null || line.isBlank()) {
            return false;
        }
        if (line.contains("NotificationGlass")
                || line.contains("notificationglass")
                || line.contains("LSPosed")
                || line.contains("Xposed")
                || line.contains("FATAL EXCEPTION")
                || line.contains("AndroidRuntime")) {
            return true;
        }
        boolean isErrorOrWarn = line.contains(" E/") || line.contains(" F/")
                || line.contains(" E ") || line.contains(" F ");
        if (isErrorOrWarn && (line.contains("SystemUI")
                || line.contains("systemui")
                || line.contains("OplusQs")
                || line.contains("Keyguard")
                || line.contains("NotificationMaterial"))) {
            return true;
        }
        return false;
    }

    private static int countLines(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines++;
            }
        }
        return lines;
    }

    private static String runCommand(long seconds, String... arguments) {
        Process process = null;
        try {
            process = new ProcessBuilder(arguments).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int read;
                while ((read = reader.read(buf)) != -1) {
                    if (output.length() < 512 * 1024) {
                        output.append(buf, 0, read);
                    }
                }
            }
            if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
            return output.toString();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "";
        } catch (IOException | SecurityException unavailable) {
            return "";
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private record LogcatResult(String text, int matchedCount) {}

    record Snapshot(String text, String summary, int lines) {}
}
