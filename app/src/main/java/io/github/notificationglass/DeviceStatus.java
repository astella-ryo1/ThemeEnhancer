package io.github.notificationglass;

import android.os.Build;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

final class DeviceStatus {
    private DeviceStatus() {}

    static Device read() {
        String manufacturer = Build.MANUFACTURER;
        String model = Build.MODEL.startsWith(manufacturer) ? Build.MODEL : manufacturer + " " + Build.MODEL;
        String marketName = property("ro.vendor.oplus.market.name");
        if (!marketName.isBlank() && !model.contains(marketName)) {
            model += " / " + marketName;
        }
        String version = "Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）";
        String colorOs = readColorOsVersion();
        if (!colorOs.isBlank()) {
            version += " / ColorOS " + colorOs;
        }
        String build = property("ro.build.version.ota");
        String displayId = Build.DISPLAY == null ? "" : Build.DISPLAY.trim();
        String baseband = property("gsm.version.baseband");
        if (baseband.isBlank()) {
            String radio = Build.getRadioVersion();
            baseband = radio == null ? "" : radio.trim();
        }
        String kernel = System.getProperty("os.version", "");
        if (kernel == null || kernel.isBlank()) {
            kernel = command(1, "/system/bin/uname", "-r");
        }
        String securityPatch = Build.VERSION.SECURITY_PATCH;
        if (securityPatch == null || securityPatch.isBlank()) {
            securityPatch = property("ro.build.version.security_patch");
        }
        String hardware = property("ro.soc.model");
        if (hardware.isBlank()) {
            hardware = Build.HARDWARE == null ? "" : Build.HARDWARE.trim();
        }
        String shortModel = !marketName.isBlank() ? marketName : model;
        String compactColorOs = colorOs;
        int parenIndex = compactColorOs.indexOf('(');
        if (parenIndex > 0) {
            compactColorOs = compactColorOs.substring(0, parenIndex).trim();
        }
        String shortOs = compactColorOs.isBlank() ? ("Android " + Build.VERSION.RELEASE) : ("ColorOS " + compactColorOs);
        String summary = shortModel + " · " + shortOs;
        return new Device(
                model,
                version,
                build.isBlank() ? displayId : build,
                displayId,
                baseband.isBlank() ? "未知" : baseband,
                kernel.isBlank() ? "未知" : kernel.trim(),
                securityPatch == null || securityPatch.isBlank() ? "未知" : securityPatch.trim(),
                hardware.isBlank() ? "未知" : hardware,
                summary,
                command(2, "su", "-v"));
    }

    private static String readColorOsVersion() {
        String[] candidates = {
                property("persist.sys.oplus.ota_ver_display"),
                property("ro.build.display.id.show"),
                property("ro.build.display.id"),
                Build.DISPLAY,
                property("ro.build.version.oplusrom.display"),
                property("ro.build.version.oplusrom.confidential"),
                property("ro.build.version.oplusrom")
        };
        String best = "";
        int bestScore = -1;
        for (String raw : candidates) {
            String normalized = normalizeColorOsVersion(raw);
            if (normalized.isBlank()) {
                continue;
            }
            int score = versionSpecificity(normalized);
            if (score > bestScore) {
                bestScore = score;
                best = normalized;
            }
        }
        return best;
    }

    private static String normalizeColorOsVersion(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.getType(c) != Character.FORMAT) {
                cleaned.append(c);
            }
        }
        String value = cleaned.toString().trim();
        if (value.isEmpty()) {
            return "";
        }
        String modelPrefix = Build.MODEL + "_";
        if (value.startsWith(modelPrefix)) {
            value = value.substring(modelPrefix.length()).trim();
        }
        if (value.regionMatches(true, 0, "ColorOS", 0, 7)) {
            value = value.substring(7).trim();
        }
        return value;
    }

    private static int versionSpecificity(String value) {
        int score = 0;
        int parenStart = value.indexOf('(');
        int parenEnd = value.indexOf(')', parenStart + 1);
        if (parenStart >= 0 && parenEnd > parenStart + 1) {
            score += 100 + (parenEnd - parenStart);
        }
        int dots = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == '.') {
                dots++;
            }
        }
        score += dots * 10;
        if (!value.startsWith("V") && !value.startsWith("v")) {
            score += 5;
        }
        return score;
    }

    static String checkRoot() {
        String id = command(8, "su", "-c", "/system/bin/id -u");
        if (!"0".equals(id)) {
            return "未确认 Root 授权";
        }
        String backend = command(2, "su", "-v");
        String code = command(2, "su", "-V");
        if (backend.isBlank()) {
            return "Root 已授权";
        }
        return "Root 已授权 / " + backend + (code.matches("[0-9]+") ? "（" + code + "）" : "");
    }

    private static String property(String name) {
        return command(1, "/system/bin/getprop", name);
    }

    private static String command(long seconds, String... arguments) {
        Process process = null;
        try {
            process = new ProcessBuilder(arguments).redirectErrorStream(true).start();
            if (!process.waitFor(seconds, TimeUnit.SECONDS) || process.exitValue() != 0) {
                return "";
            }
            try (BufferedReader output = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                String line = output.readLine();
                return line == null ? "" : line.trim();
            }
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

    record Device(
            String model,
            String version,
            String build,
            String displayId,
            String baseband,
            String kernel,
            String securityPatch,
            String hardware,
            String summary,
            String rootBackend
    ) {}
}
