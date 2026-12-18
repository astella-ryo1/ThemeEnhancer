package io.github.notificationglass;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.ImageView;

import java.util.WeakHashMap;

final class DarkSurfaceColors {
    static boolean colorful(ColorStateList colors, View view) {
        return colors != null && (colorful(colors.getDefaultColor())
                || colorful(colors.getColorForState(view.getDrawableState(), colors.getDefaultColor())));
    }

    private static boolean colorful(int color) {
        int high = Math.max(Color.red(color), Math.max(Color.green(color), Color.blue(color)));
        int low = Math.min(Color.red(color), Math.min(Color.green(color), Color.blue(color)));
        return high - low >= 24 || high - low >= 12 && high - low >= high * .25f;
    }

    static boolean neutralText(int color, boolean disabled) {
        return Color.alpha(color) >= 24 && !colorful(color) && (disabled || luminance(color) < 174);
    }

    private static int luminance(int color) {
        return (299 * Color.red(color) + 587 * Color.green(color) + 114 * Color.blue(color)) / 1000;
    }

    static boolean isMonochromeDarkIcon(ImageView view) {
        Drawable drawable = view.getDrawable();
        String name = DarkOverlayAppearance.entry(view);
        return drawable != null && !(drawable instanceof AdaptiveIconDrawable || drawable instanceof BitmapDrawable)
                && !name.contains("app_icon") && !name.contains("avatar") && !name.contains("badge")
                && !DarkOverlayAppearance.namedType(view.getClass(), "Badge", "RedDot")
                && Math.max(view.getWidth(), view.getHeight()) <= 68f * DarkOverlayAppearance.density(view)
                && !colorful(view.getImageTintList(), view) && isMonochromeDarkDrawable(drawable.getCurrent());
    }

    static boolean isMonochromeDarkDrawable(Drawable drawable) {
        return neutralTone(drawable) == -1;
    }

    static boolean isLightNeutralBackground(View view) {
        Drawable drawable = view.getBackground();
        return drawable != null && !colorful(view.getBackgroundTintList(), view)
                && neutralTone(drawable.getCurrent()) == 1;
    }

    private static final WeakHashMap<Drawable, Integer> TONES = new WeakHashMap<>();

    private static int neutralTone(Drawable drawable) {
        if (drawable == null || drawable instanceof BitmapDrawable || drawable instanceof AdaptiveIconDrawable) {
            return 0;
        }
        if (drawable instanceof RippleDrawable ripple) {
            for (int i = 0; i < ripple.getNumberOfLayers(); i++) {
                if (ripple.getId(i) != android.R.id.mask) {
                    return neutralTone(ripple.getDrawable(i));
                }
            }
            return 0;
        }
        if (drawable instanceof ColorDrawable color) {
            return solidTone(color.getColor());
        }
        if (drawable instanceof GradientDrawable gradient && gradient.getColor() != null) {
            ColorStateList colors = gradient.getColor();
            return solidTone(colors.getColorForState(drawable.getState(), colors.getDefaultColor()));
        }
        synchronized (TONES) {
            Integer cached = drawable.isStateful() ? null : TONES.get(drawable);
            if (cached != null) {
                return cached;
            }
            int tone = sampleTone(drawable);
            if (!drawable.isStateful()) {
                TONES.put(drawable, tone);
            }
            return tone;
        }
    }

    private static final Bitmap SAMPLE = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888);
    private static final Canvas SAMPLE_CANVAS = new Canvas(SAMPLE);
    private static final int[] PIXELS = new int[400];

    static int solidTone(int color) {
        if (colorful(color) || Color.alpha(color) < 24) {
            return 0;
        }
        int brightness = luminance(color);
        return brightness < 105 ? -1 : brightness > 174 && Color.alpha(color) >= 120 ? 1 : 0;
    }

    private static int sampleTone(Drawable drawable) {
        Rect before = drawable.copyBounds();
        Drawable.Callback callback = drawable.getCallback();
        drawable.setCallback(null);
        try {
            SAMPLE.eraseColor(Color.TRANSPARENT);
            drawable.setBounds(0, 0, 20, 20);
            drawable.draw(SAMPLE_CANVAS);
        } catch (RuntimeException ignored) {
            return 0;
        } finally {
            drawable.setBounds(before);
            drawable.setCallback(callback);
        }
        SAMPLE.getPixels(PIXELS, 0, 20, 0, 0, 20, 20);
        int count = 0;
        int brightness = 0;
        int opaque = 0;
        for (int pixel : PIXELS) {
            int alpha = Color.alpha(pixel);
            if (alpha < 24) {
                continue;
            }
            if (colorful(pixel)) {
                return 0;
            }
            count++;
            brightness += luminance(pixel);
            if (alpha >= 120) {
                opaque++;
            }
        }
        if (count == 0) {
            return 0;
        }
        return brightness < 105 * count ? -1 : brightness > 174 * count && opaque >= 160 ? 1 : 0;
    }

}
