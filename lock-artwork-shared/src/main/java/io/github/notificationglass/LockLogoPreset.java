package io.github.notificationglass;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

final class LockLogoPreset {
    private static final String ATLAS = "lock-logo-presets.png";
    // Coordinates of the stock wordmark and divider in the 323 × 40 lock-screen strip.
    private static final float STOCK_CENTER_Y = 17.5f;
    private static final float STOCK_TEXT_HEIGHT = 28f;
    private static final float STOCK_RIGHT = 148f;
    private static final float STRIP_HEIGHT = 40f;

    private static final Map<String, Mark> MARKS = Map.of(
            "Apple", new Mark(new Rect(214, 31, 738, 209), 75, 199),
            "Samsung", new Mark(new Rect(981, 79, 1568, 176), 81, 173),
            "HUAWEI", new Mark(new Rect(214, 271, 753, 362), 273, 360),
            "Xiaomi", new Mark(new Rect(986, 271, 1559, 363), 274, 360),
            "vivo", new Mark(new Rect(231, 400, 735, 536), 402, 534),
            "HONOR", new Mark(new Rect(1000, 424, 1550, 532), 427, 529),
            "Redmi", new Mark(new Rect(235, 590, 723, 691), 593, 688),
            "OnePlus", new Mark(new Rect(967, 561, 1577, 698), 583, 677),
            "realme", new Mark(new Rect(219, 725, 747, 855), 727, 852),
            "iQOO", new Mark(new Rect(1024, 737, 1509, 862), 740, 859));

    private LockLogoPreset() {}

    static RectF destination(String brand) {
        Mark mark = MARKS.get(brand);
        if (mark == null) {
            return new RectF(0, 0, 149, STRIP_HEIGHT);
        }
        Rect crop = mark.crop();
        float center = (mark.textTop() + mark.textBottom()) / 2f - crop.top;
        float scale = Math.min(STOCK_RIGHT / crop.width(),
                STOCK_TEXT_HEIGHT / (mark.textBottom() - mark.textTop()));
        scale = Math.min(scale, Math.min(STOCK_CENTER_Y / center,
                (STRIP_HEIGHT - STOCK_CENTER_Y) / (crop.height() - center)));
        float left = STOCK_RIGHT - crop.width() * scale;
        float top = STOCK_CENTER_Y - center * scale;
        return new RectF(left, top, STOCK_RIGHT, top + crop.height() * scale);
    }

    static Bitmap load(Context context, String packageName, String brand) {
        Mark mark = MARKS.get(brand);
        if (mark == null) {
            return null;
        }
        try {
            Context assets = packageName.equals(context.getPackageName()) ? context
                    : context.createPackageContext(packageName, 0);
            try (InputStream source = assets.getAssets().open(ATLAS)) {
                BitmapRegionDecoder decoder = BitmapRegionDecoder.newInstance(source);
                if (decoder == null) {
                    return null;
                }
                try {
                    return decoder.decodeRegion(mark.crop(), null);
                } finally {
                    decoder.recycle();
                }
            }
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException error) {
            Log.w("LockArtwork", "Could not load Logo preset " + brand, error);
            return null;
        }
    }
    private record Mark(Rect crop, int textTop, int textBottom) {}
}
