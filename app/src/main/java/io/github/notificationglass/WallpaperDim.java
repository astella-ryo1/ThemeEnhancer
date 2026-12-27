package io.github.notificationglass;

import android.graphics.Bitmap;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;

final class WallpaperDim {
    private WallpaperDim() {
    }

    static int brightnessForWhiteText(Bitmap image) {
        if (image == null || image.isRecycled()) {
            return 255;
        }
        return brightnessForWhiteText(image.getWidth(), image.getHeight(), image::getPixel);
    }

    static int brightnessForWhiteText(int width, int height, IntBinaryOperator pixelAt) {
        if (width <= 0 || height <= 0 || pixelAt == null) {
            return 255;
        }
        int[] samples = new int[100];
        for (int row = 0; row < 10; row++) {
            int y = Math.min(height - 1, height * (2 * row + 1) / 20);
            for (int col = 0; col < 10; col++) {
                int x = Math.min(width - 1, width * (2 * col + 1) / 20);
                int pixel = pixelAt.applyAsInt(x, y);
                int r = (pixel >>> 16) & 0xff;
                int g = (pixel >>> 8) & 0xff;
                int b = pixel & 0xff;
                samples[row * 10 + col] = (54 * r + 183 * g + 19 * b) >> 8;
            }
        }
        Arrays.sort(samples);
        return samples[85] > 114 ? 255 * 114 / samples[85] : 255;
    }

    // A solid page already incorporates white-text protection and night mode in its RGB.
    static int filterDim(boolean solid, int contrastBrightness, boolean nightDim) {
        return solid ? 255 : resolveDim(contrastBrightness, nightDim, ThemeBackgrounds.NIGHT_BRIGHTNESS);
    }

    static int resolveDim(int contrastBrightness, boolean nightDim, int nightCap) {
        int clamped = Math.max(0, Math.min(255, contrastBrightness));
        return nightDim ? Math.min(clamped, nightCap) : clamped;
    }
}
