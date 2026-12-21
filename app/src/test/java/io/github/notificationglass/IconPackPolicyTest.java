package io.github.notificationglass;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Standalone icon pack policy tests. Run with javac and java, without the Android runtime. */
public final class IconPackPolicyTest {
    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static File writeZip(File dir, String name, String... entries) throws IOException {
        File out = new File(dir, name);
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
            for (String entry : entries) {
                zos.putNextEntry(new ZipEntry(entry));
                zos.write(new byte[]{1, 2, 3, 4});
                zos.closeEntry();
            }
        }
        return out;
    }

    private static IconPackPolicy.EntryPixelProbe mockProbe(Map<String, IconPackPolicy.AlphaStats> statsByEntry) {
        return new IconPackPolicy.EntryPixelProbe() {
            @Override
            public IconPackPolicy.AlphaStats inspect(ZipFile zip, ZipEntry entry) {
                return statsByEntry.get(entry.getName());
            }
        };
    }

    private static IconPackPolicy.AlphaStats stats(float nonEmptyRatio, float solidRatio) {
        int total = 1000;
        return new IconPackPolicy.AlphaStats(
                10, 100, total, Math.round(total * nonEmptyRatio), Math.round(total * solidRatio));
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteRecursive(c);
            }
        }
        f.delete();
    }

    public static void main(String[] args) throws Exception {
        File tmpDir = Files.createTempDirectory("icon-pack-policy-test").toFile();
        try {
            File iconsZip = writeZip(tmpDir, "icons", "res/drawable-xxhdpi/ic_launcher_weather.png");
            File configFile = new File(tmpDir, "config");
            Files.write(configFile.toPath(), "{\"icons\":[]}".getBytes(StandardCharsets.UTF_8));

            // 1. analyzeArgbPixels threshold assertions (alpha > 16 non-empty, alpha >= 160 solid)
            int[] px = {
                    0x00ffffff, // a=0
                    0x10ffffff, // a=16 (not nonEmpty)
                    0x11ffffff, // a=17 (nonEmpty)
                    0x9fffffff, // a=159 (nonEmpty, not solid)
                    0xa0ffffff, // a=160 (nonEmpty + solid)
                    0xffffffff  // a=255 (nonEmpty + solid)
            };
            IconPackPolicy.AlphaStats s = IconPackPolicy.analyzeArgbPixels(px, 3, 2);
            check(s.totalPixels == 6 && s.nonEmptyPixels == 4 && s.solidPixels == 2,
                    "analyzeArgbPixels counts mismatch: " + s.nonEmptyPixels + "/" + s.solidPixels);
            check(Math.abs(s.nonEmptyRatio() - (4f / 6f)) < 1e-5f, "nonEmptyRatio mismatch");
            check(Math.abs(s.solidRatio() - (2f / 6f)) < 1e-5f, "solidRatio mismatch");
            IconPackPolicy.AlphaStats emptyStats = IconPackPolicy.analyzeArgbPixels(null, 0, 0);
            check(emptyStats.nonEmptyRatio() == 0f && emptyStats.solidRatio() == 0f, "null pixels safe");

            // 2. A1: CUSTOM_FULL_MASK with stale icon_pack_name (must NOT misclassify as EXTERNAL_APK)
            File launcherA1 = writeZip(tmpDir, "launcher_a1",
                    "res/drawable-xxhdpi/new_iphone_style_mask.png",
                    "res/drawable-xxhdpi/new_iphone_style_bg.png");
            Map<String, IconPackPolicy.AlphaStats> probeA1 = new HashMap<>();
            probeA1.put("res/drawable-xxhdpi/new_iphone_style_mask.png", stats(0.80f, 0.80f));
            probeA1.put("res/drawable-xxhdpi/new_iphone_style_bg.png", stats(0.90f, 0.85f));
            IconPackPolicy.Profile pA1 = IconPackPolicy.classify(
                    17L, 5L << 4, "com.ios.iconpack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pA1.type == IconPackPolicy.IconPackType.CUSTOM_FULL_MASK, "A1 type");
            check(pA1.supportsZipStyle() && pA1.supportsCustomOrnaments() && pA1.supportsThirdPartyMatte()
                    && !pA1.isBypassed(), "A1 capabilities");
            check("new_iphone_style_bg.png".equals(pA1.backdropFileName()), "A1 backdrop filename");
            check("new_iphone_style_mask.png".equals(pA1.maskFileName()), "A1 mask filename");
            check(pA1.externalPackName.isEmpty(), "A1 must ignore stale icon_pack_name");

            // Stale icon_pack_name must NOT pollute fingerprint in theme icon pack mode
            IconPackPolicy.Profile pA1OtherStale = IconPackPolicy.classify(
                    17L, 5L << 4, "com.different.stale.pack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pA1.fingerprint.equals(pA1OtherStale.fingerprint),
                    "stale icon_pack_name must not pollute theme-mode fingerprint");

            // 3. A2: THEME_FULL_MASK using fallback candidate names icon_mask.png / icon_bg.png
            File launcherA2 = writeZip(tmpDir, "launcher_a2",
                    "res/drawable-xhdpi/icon_mask.png",
                    "res/drawable-xhdpi/icon_bg.png");
            Map<String, IconPackPolicy.AlphaStats> probeA2 = new HashMap<>();
            probeA2.put("res/drawable-xhdpi/icon_mask.png", stats(0.50f, 0.50f));
            probeA2.put("res/drawable-xhdpi/icon_bg.png", stats(0.80f, 0.65f));
            IconPackPolicy.Profile pA2 = IconPackPolicy.classify(
                    17L, 0L, "", false,
                    iconsZip, launcherA2, configFile, mockProbe(probeA2));
            check(pA2.type == IconPackPolicy.IconPackType.THEME_FULL_MASK, "A2 type");
            check(pA2.supportsZipStyle() && !pA2.supportsCustomOrnaments() && pA2.supportsThirdPartyMatte(),
                    "A2 capabilities");
            check("icon_bg.png".equals(pA2.backdropFileName()), "A2 backdrop fallback name");
            check("icon_mask.png".equals(pA2.maskFileName()), "A2 mask fallback name");
            check(!pA1.fingerprint.equals(pA2.fingerprint), "fingerprint changes across packs");

            // 4. B: THEME_FRAMELESS (COVER priority over mask+bg)
            File launcherCover = writeZip(tmpDir, "launcher_cover",
                    "res/drawable-xxhdpi/iphone_style_bg.png",
                    "res/drawable-xxhdpi/new_iphone_style_mask.png",
                    "res/drawable-xxhdpi/new_iphone_style_bg.png");
            IconPackPolicy.Profile pCover = IconPackPolicy.classify(
                    17L, 0L, "", true,
                    iconsZip, launcherCover, configFile, mockProbe(probeA1));
            check(pCover.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pCover.isBypassed(),
                    "COVER must bypass as THEME_FRAMELESS");

            // 5. B: THEME_FRAMELESS (hollow/transparent backdrop solidRatio < 0.40)
            Map<String, IconPackPolicy.AlphaStats> probeHollow = new HashMap<>();
            probeHollow.put("res/drawable-xxhdpi/new_iphone_style_mask.png", stats(0.80f, 0.80f));
            probeHollow.put("res/drawable-xxhdpi/new_iphone_style_bg.png", stats(0.50f, 0.25f));
            IconPackPolicy.Profile pHollow = IconPackPolicy.classify(
                    17L, 0L, "", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeHollow));
            check(pHollow.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pHollow.isBypassed(),
                    "hollow backdrop must bypass");

            // 6. B: THEME_FRAMELESS (blank mask nonEmptyRatio < 0.05)
            Map<String, IconPackPolicy.AlphaStats> probeBlankMask = new HashMap<>();
            probeBlankMask.put("res/drawable-xxhdpi/new_iphone_style_mask.png", stats(0.02f, 0.01f));
            probeBlankMask.put("res/drawable-xxhdpi/new_iphone_style_bg.png", stats(0.90f, 0.90f));
            IconPackPolicy.Profile pBlankMask = IconPackPolicy.classify(
                    17L, 0L, "", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeBlankMask));
            check(pBlankMask.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pBlankMask.isBypassed(),
                    "blank mask must bypass");

            // 7. B: THEME_FRAMELESS (SCALE - no mask/bg)
            File launcherScale = writeZip(tmpDir, "launcher_scale", "res/drawable-xxhdpi/other.png");
            IconPackPolicy.Profile pScale = IconPackPolicy.classify(
                    17L, 0L, "", true,
                    iconsZip, launcherScale, configFile, mockProbe(probeA1));
            check(pScale.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pScale.isBypassed(),
                    "SCALE without mask/bg must bypass");

            // 8. C: SYSTEM_DEFAULT (residual zips + UXIcon mode) & no archives fallback
            IconPackPolicy.Profile pSysResidual = IconPackPolicy.classify(
                    0L, 1L << 4, "com.ios.iconpack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pSysResidual.type == IconPackPolicy.IconPackType.SYSTEM_DEFAULT && pSysResidual.isBypassed(),
                    "UXIcon mode with residual zip must be SYSTEM_DEFAULT");
            IconPackPolicy.Profile pSysResidual2 = IconPackPolicy.classify(
                    0L, 1L << 4, "com.other.pack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pSysResidual.fingerprint.equals(pSysResidual2.fingerprint),
                    "stale icon_pack_name must not pollute SYSTEM_DEFAULT fingerprint");

            File missingFile = new File(tmpDir, "does_not_exist");
            IconPackPolicy.Profile pSysNoArchive = IconPackPolicy.classify(
                    -1L, -1L, "", false,
                    missingFile, missingFile, missingFile, mockProbe(probeA1));
            check(pSysNoArchive.type == IconPackPolicy.IconPackType.SYSTEM_DEFAULT && pSysNoArchive.isBypassed(),
                    "themeFlags < 0 without archives must be SYSTEM_DEFAULT");

            // 9. D: EXTERNAL_APK (residual zips + UXIcon mode + uxTheme == 5)
            IconPackPolicy.Profile pExt1 = IconPackPolicy.classify(
                    0L, 5L << 4, "com.ios.iconpack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pExt1.type == IconPackPolicy.IconPackType.EXTERNAL_APK && pExt1.isBypassed(),
                    "uxTheme == 5 in UXIcon mode must be EXTERNAL_APK");
            check("com.ios.iconpack".equals(pExt1.externalPackName), "EXTERNAL_APK pack name");

            IconPackPolicy.Profile pExt2 = IconPackPolicy.classify(
                    0L, 5L << 4, "com.pixel.iconpack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(!pExt1.fingerprint.equals(pExt2.fingerprint),
                    "switching external APK pack must change fingerprint");

            // 10. Corrupt zip resilience
            File corruptZip = new File(tmpDir, "launcher_corrupt");
            Files.write(corruptZip.toPath(), "not-a-valid-zip".getBytes(StandardCharsets.UTF_8));
            IconPackPolicy.Profile pCorrupt = IconPackPolicy.classify(
                    17L, 0L, "", true,
                    iconsZip, corruptZip, configFile, mockProbe(probeA1));
            check(pCorrupt.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pCorrupt.isBypassed(),
                    "corrupt zip must degrade safely to THEME_FRAMELESS");

            // 11. Unrelated UXIcon bits in theme mode must not churn fingerprint
            IconPackPolicy.Profile pA1Bits = IconPackPolicy.classify(
                    17L, (1L << 4) | (1L << 12) | (3L << 20), "com.ios.iconpack", true,
                    iconsZip, launcherA1, configFile, mockProbe(probeA1));
            check(pA1.fingerprint.equals(pA1Bits.fingerprint),
                    "unrelated uxIconConfig bits in theme mode must not churn fingerprint");

            // 12. Null probe and exact coverage boundary thresholds
            IconPackPolicy.Profile pNullProbe = IconPackPolicy.classify(
                    17L, 0L, "", true, iconsZip, launcherA1, configFile, null);
            check(pNullProbe.type == IconPackPolicy.IconPackType.THEME_FRAMELESS && pNullProbe.isBypassed(),
                    "null probe must degrade to THEME_FRAMELESS");
            check(IconPackPolicy.extractUxTheme(-1L) == -1, "uxIconConfig -1L must extract -1");
            Map<String, IconPackPolicy.AlphaStats> boundaryBelow = new HashMap<>();
            boundaryBelow.put("res/drawable-xxhdpi/new_iphone_style_mask.png",
                    new IconPackPolicy.AlphaStats(10, 10, 1000, 49, 49));
            boundaryBelow.put("res/drawable-xxhdpi/new_iphone_style_bg.png",
                    new IconPackPolicy.AlphaStats(10, 10, 1000, 400, 400));
            IconPackPolicy.Profile pBelowMask = IconPackPolicy.classify(
                    17L, 0L, "", true, iconsZip, launcherA1, configFile, mockProbe(boundaryBelow));
            check(pBelowMask.type == IconPackPolicy.IconPackType.THEME_FRAMELESS,
                    "mask coverage below 5% must be THEME_FRAMELESS");
            Map<String, IconPackPolicy.AlphaStats> boundaryExact = new HashMap<>();
            boundaryExact.put("res/drawable-xxhdpi/new_iphone_style_mask.png",
                    new IconPackPolicy.AlphaStats(10, 10, 1000, 50, 50));
            boundaryExact.put("res/drawable-xxhdpi/new_iphone_style_bg.png",
                    new IconPackPolicy.AlphaStats(10, 10, 1000, 400, 400));
            IconPackPolicy.Profile pExact = IconPackPolicy.classify(
                    17L, 0L, "", true, iconsZip, launcherA1, configFile, mockProbe(boundaryExact));
            check(pExact.type == IconPackPolicy.IconPackType.CUSTOM_FULL_MASK,
                    "exact 5% mask and 40% backdrop coverage must pass");

            // 13. Probe downsampling bounds, power-of-2 guarantee, and integer overflow resilience
            check(IconPackPolicy.MAX_PROBE_EDGE == 512
                    && IconPackPolicy.MAX_PROBE_PIXELS == 512L * 512L, "probe limits mismatch");
            check(IconPackPolicy.computeProbeSampleSize(0, 0) == 0, "0x0 sample");
            check(IconPackPolicy.computeProbeSampleSize(0, 100) == 0, "0x100 sample");
            check(IconPackPolicy.computeProbeSampleSize(100, 0) == 0, "100x0 sample");
            check(IconPackPolicy.computeProbeSampleSize(-1, 100) == 0, "negative width sample");
            check(IconPackPolicy.computeProbeSampleSize(100, -1) == 0, "negative height sample");
            check(IconPackPolicy.computeProbeSampleSize(Integer.MIN_VALUE, 100) == 0, "MIN_VALUE width sample");
            check(IconPackPolicy.computeProbeSampleSize(Integer.MIN_VALUE, Integer.MIN_VALUE) == 0, "MIN_VALUE both");

            int[][] sampleCases = {
                    {1, 1, 1},
                    {512, 512, 1},
                    {513, 512, 2},
                    {512, 513, 2},
                    {1024, 1024, 2},
                    {1025, 1024, 4},
                    {2000, 1, 4},
                    {Integer.MAX_VALUE, 1, 1 << 22},
                    {1, Integer.MAX_VALUE, 1 << 22},
                    {Integer.MAX_VALUE, Integer.MAX_VALUE, 1 << 22}
            };
            for (int[] c : sampleCases) {
                int w = c[0], h = c[1], expected = c[2];
                int sample = IconPackPolicy.computeProbeSampleSize(w, h);
                check(sample == expected, "computeProbeSampleSize(" + w + "," + h + ") got " + sample + " want " + expected);
                check(sample > 0 && (sample & (sample - 1)) == 0, "sample must be power of 2");
                long sw = ((long) w + sample - 1L) / sample;
                long sh = ((long) h + sample - 1L) / sample;
                check(sw <= IconPackPolicy.MAX_PROBE_EDGE && sh <= IconPackPolicy.MAX_PROBE_EDGE
                        && sw * sh <= IconPackPolicy.MAX_PROBE_PIXELS, "scaled probe dims must fit limits");
            }

            // 14. analyzeArgbPixels overflow, short-array, and long-array tail bounds
            IconPackPolicy.AlphaStats negDims = IconPackPolicy.analyzeArgbPixels(px, -3, 2);
            check(negDims.totalPixels == 0, "negative width must yield empty stats");
            IconPackPolicy.AlphaStats emptyArr = IconPackPolicy.analyzeArgbPixels(new int[0], 2, 2);
            check(emptyArr.totalPixels == 0 && emptyArr.nonEmptyRatio() == 0f, "empty array safe");
            IconPackPolicy.AlphaStats shortArr = IconPackPolicy.analyzeArgbPixels(new int[]{0xffffffff, 0x00000000, 0xffffffff}, 10, 10);
            check(shortArr.totalPixels == 3 && shortArr.nonEmptyPixels == 2 && shortArr.solidPixels == 2,
                    "short array must clamp to pixels.length");
            IconPackPolicy.AlphaStats hugeDims = IconPackPolicy.analyzeArgbPixels(
                    new int[]{0xffffffff, 0x00000000}, Integer.MAX_VALUE, Integer.MAX_VALUE);
            check(hugeDims.totalPixels == 2 && hugeDims.nonEmptyPixels == 1 && hugeDims.solidPixels == 1,
                    "huge dimensions must not overflow");
            IconPackPolicy.AlphaStats longArr = IconPackPolicy.analyzeArgbPixels(
                    new int[]{0x00000000, 0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff}, 2, 1);
            check(longArr.totalPixels == 2 && longArr.nonEmptyPixels == 1 && longArr.solidPixels == 1,
                    "long array must ignore tail beyond w*h");

            System.out.println("IconPackPolicyTest: all cases passed");
        } finally {
            deleteRecursive(tmpDir);
        }
    }
}
