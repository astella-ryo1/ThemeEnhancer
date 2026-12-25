package io.github.notificationglass;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

final class RootScopeRestarter {
    private static final int MAX_OUTPUT_CHARS = 64 * 1024;
    private static final long TIMEOUT_SECONDS = 15L;
    private static final String MARKER_ROOT_OK = "NG_ROOT_OK";
    private static final String MARKER_NO_ROOT = "NG_NO_ROOT";
    private static final String MARKER_OK_PREFIX = "NG_OK:";
    private static final String MARKER_FAIL_PREFIX = "NG_FAIL:";
    private static final String MARKER_SYSUI_OK = "NG_SYSUI_OK";
    private static final String PHONE_SKIP_MESSAGE =
            "「电话服务」暂未注入，不会强制断网重启，可在下次重启手机后自动生效。";
    private static final String NO_ROOT_MESSAGE =
            "未获取 Root 权限，请在 Root 管理器授权后重试，或在 LSPosed 中手动重启系统界面。";

    private RootScopeRestarter() {
    }

    record Plan(List<String> regularPackages, boolean restartSystemUi, boolean skippedPhone, String shellScript) {}

    record Result(boolean rootGranted, boolean success, int stoppedCount, List<String> failedPackages,
            boolean systemUiRestarted, boolean skippedPhone, String message) {}

    static boolean isSafePackageName(String pkg) {
        return isSafePackageName(pkg, ScopeRestarter.isRestartableScope(pkg));
    }

    static boolean isSafePackageName(String pkg, boolean isRestartableScope) {
        return pkg != null && pkg.matches("[a-zA-Z0-9._]+") && isRestartableScope;
    }

    static Plan buildPlan(List<String> requestedPackages, boolean includePhoneNotice) {
        return buildPlan(requestedPackages, includePhoneNotice, ScopeRestarter::isRestartableScope);
    }

    static Plan buildPlan(List<String> requestedPackages, boolean includePhoneNotice,
            Predicate<String> scopeCheck) {
        Set<String> valid = new LinkedHashSet<>();
        if (requestedPackages != null) {
            for (String pkg : requestedPackages) {
                if (isSafePackageName(pkg, scopeCheck != null && scopeCheck.test(pkg))) {
                    valid.add(pkg);
                }
            }
        }
        boolean skippedPhone = valid.remove(PhoneSettingsBackgrounds.PACKAGE) || includePhoneNotice;
        boolean restartSystemUi = valid.remove(ControlActivity.SYSTEM_UI);
        List<String> regularPackages = new ArrayList<>(valid);
        if (regularPackages.isEmpty() && !restartSystemUi) {
            return new Plan(regularPackages, false, skippedPhone, null);
        }
        StringBuilder script = new StringBuilder();
        script.append("if [ \"$(/system/bin/id -u 2>/dev/null)\" != \"0\" ]; then echo ")
                .append(MARKER_NO_ROOT).append("; exit 1; fi\n");
        script.append("echo ").append(MARKER_ROOT_OK).append('\n');
        for (String pkg : regularPackages) {
            script.append("if /system/bin/am force-stop ").append(pkg)
                    .append(" >/dev/null 2>&1; then echo ").append(MARKER_OK_PREFIX).append(pkg)
                    .append("; else echo ").append(MARKER_FAIL_PREFIX).append(pkg).append("; fi\n");
        }
        if (restartSystemUi) {
            script.append("PIDS=$(pidof com.android.systemui 2>/dev/null)\n");
            script.append("if [ -n \"$PIDS\" ] && kill -9 $PIDS 2>/dev/null; then echo ")
                    .append(MARKER_SYSUI_OK)
                    .append("; elif command -v killall >/dev/null 2>&1 && killall -9 com.android.systemui 2>/dev/null; then echo ")
                    .append(MARKER_SYSUI_OK)
                    .append("; else echo NG_SYSUI_FAIL; fi\n");
        }
        return new Plan(regularPackages, restartSystemUi, skippedPhone, script.toString());
    }

    static Result parseOutput(int exitCode, String output, Plan plan) {
        if (plan.shellScript() == null) {
            return plan.skippedPhone()
                    ? new Result(true, false, 0, List.of(), false, true, PHONE_SKIP_MESSAGE)
                    : new Result(true, false, 0, List.of(), false, false, "未选中可重启的作用域。");
        }
        String text = output == null ? "" : output;
        boolean sawRootOk = false;
        boolean sawNoRoot = false;
        int stoppedCount = 0;
        List<String> failedPackages = new ArrayList<>();
        boolean systemUiRestarted = false;
        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (MARKER_ROOT_OK.equals(line)) {
                sawRootOk = true;
            } else if (MARKER_NO_ROOT.equals(line)) {
                sawNoRoot = true;
            } else if (line.startsWith(MARKER_OK_PREFIX)) {
                stoppedCount++;
            } else if (line.startsWith(MARKER_FAIL_PREFIX)) {
                failedPackages.add(line.substring(MARKER_FAIL_PREFIX.length()));
            } else if (MARKER_SYSUI_OK.equals(line)) {
                systemUiRestarted = true;
            }
        }
        if (!sawRootOk || sawNoRoot) {
            return new Result(false, false, 0, List.of(), false, plan.skippedPhone(), NO_ROOT_MESSAGE);
        }
        List<String> messages = new ArrayList<>();
        if (stoppedCount > 0) {
            messages.add("已通过 Root 停止 " + stoppedCount + " 个应用，下次进入时重新启动。");
        }
        if (!failedPackages.isEmpty()) {
            messages.add("处理失败：" + String.join("、", failedPackages) + "。");
        }
        if (plan.restartSystemUi()) {
            if (systemUiRestarted) {
                messages.add("已通过 Root 重启系统界面，正在重新检测激活状态…");
            } else {
                messages.add("重启系统界面失败，请检查 Root 权限或手动在 LSPosed 中重启。");
            }
        }
        if (plan.skippedPhone()) {
            messages.add(PHONE_SKIP_MESSAGE);
        }
        if (messages.isEmpty()) {
            messages.add(exitCode == 0 ? "已完成重启操作。" : NO_ROOT_MESSAGE);
        }
        boolean success = stoppedCount > 0 || systemUiRestarted;
        return new Result(true, success, stoppedCount, failedPackages, systemUiRestarted,
                plan.skippedPhone(), String.join("\n", messages));
    }

    static Result restart(List<String> requestedPackages, boolean includePhoneNotice) {
        Plan plan = buildPlan(requestedPackages, includePhoneNotice);
        if (plan.shellScript() == null) {
            return parseOutput(0, "", plan);
        }
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", plan.shellScript()).redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buf = new char[2048];
                int read;
                while ((read = reader.read(buf)) != -1) {
                    if (output.length() < MAX_OUTPUT_CHARS) {
                        int remaining = MAX_OUTPUT_CHARS - output.length();
                        output.append(buf, 0, Math.min(read, remaining));
                    }
                }
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return new Result(false, false, 0, List.of(), false, plan.skippedPhone(),
                        "等待 Root 授权或执行超时，请检查 Root 管理器后重试。");
            }
            return parseOutput(process.exitValue(), output.toString(), plan);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new Result(false, false, 0, List.of(), false, plan.skippedPhone(),
                    "重启操作被中断，请重试。");
        } catch (IOException | SecurityException unavailable) {
            return new Result(false, false, 0, List.of(), false, plan.skippedPhone(), NO_ROOT_MESSAGE);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }
}
