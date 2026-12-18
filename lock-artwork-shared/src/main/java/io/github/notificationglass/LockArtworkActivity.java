package io.github.notificationglass;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.AtomicFile;
import android.util.Log;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static io.github.notificationglass.LockArtworkProvider.*;

public final class LockArtworkActivity extends Activity {
    static final String PAGE = "artwork_page";
    static final String EXTRA_UI_THEME_MODE = "ui_theme_mode";
    static final String EXTRA_UI_THEME_COLOR = "ui_theme_color";
    static final String EXTRA_UI_BG_MODE = "ui_bg_mode";
    static final String EXTRA_UI_BG_COLOR = "ui_bg_color";
    static final String EXTRA_UI_CARD_COLOR = "ui_card_color";
    static final String EXTRA_UI_BAR_COLOR = "ui_bar_color";
    static final String EXTRA_UI_LIGHT_BARS = "ui_light_bars";
    static final String EXTRA_UI_WALLPAPER_FILE = "ui_wallpaper_file";
    static final String EXTRA_UI_WALLPAPER_ASSET = "ui_wallpaper_asset";
    static final String EXTRA_UI_WALLPAPER_ARCHIVE = "ui_wallpaper_archive";
    static final String EXTRA_UI_WALLPAPER_ENTRY = "ui_wallpaper_entry";
    static final String EXTRA_UI_BLUR_DP = "ui_blur_dp";
    static final String EXTRA_UI_BRIGHTNESS = "ui_brightness";
    static final String EXTRA_UI_CONTRAST = "ui_contrast";
    static final String EXTRA_UI_SATURATION = "ui_saturation";
    private static final int PICK_IMAGE = 41;
    private static final int PICK_FREE_IMAGE = 42;
    private static final String DRAFT_URI = "draft_uri";
    private static final String DRAFT_FREE = "draft_free";
    private static final String CROP_POSITION = "crop_position";
    private static final ExecutorService FILES = Executors.newSingleThreadExecutor();

    private SettingsUi ui;
    private SharedPreferences options;
    private boolean logo;
    private boolean syncing;
    private boolean saving;
    private boolean reading;
    private Uri draft;
    private boolean draftFree;
    private Crop crop;
    private Switch show;
    private LinearLayout actions;
    private View selectPresetRow;
    private TextView selectPresetValue;
    private View restoreWrapper;
    private ImageView preview;
    private Bitmap backgroundWallpaper;
    private BroadcastReceiver artworkPackages;
    private LinearLayout toolbarHeader;
    private TextView titleView;
    private View scrollBodyView;
    private View cropFooterView;
    private int statusBarInset;
    private int navBarInset;
    private boolean lastLightStatusBars = true;
    private boolean lastLightNavBars = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (closeIfManaged()) {
            return;
        }
        logo = LOGO.equals(getIntent().getStringExtra(PAGE));
        options = preferences(this);
        ui = new SettingsUi(this);
        ui.enableEdgeToEdge();
        applySyncedTheme();
        showSettings();
        if (state != null) {
            Uri source = state.getParcelable(DRAFT_URI, Uri.class);
            if (source != null && show.isChecked()) {
                loadCrop(source, state.getBoolean(DRAFT_FREE), state.getFloatArray(CROP_POSITION));
            }
        }
    }

    private void applySyncedTheme() {
        Intent intent = getIntent();
        if (intent == null || !intent.hasExtra(EXTRA_UI_THEME_MODE)) {
            ui.setMonochromeTheme();
            return;
        }
        int mode = intent.getIntExtra(EXTRA_UI_THEME_MODE, 0);
        if (mode == 0) {
            ui.setMonochromeTheme();
        } else {
            ui.setThemeColor(intent.getIntExtra(EXTRA_UI_THEME_COLOR, 0xff344c9c));
        }
    }

    private int resolvedCardColor() {
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra(EXTRA_UI_CARD_COLOR)) {
            return intent.getIntExtra(EXTRA_UI_CARD_COLOR, ui.surface);
        }
        return ui.surface;
    }

    private Rect resolveFullDisplayBounds() {
        try {
            Rect bounds = getWindowManager().getCurrentWindowMetrics().getBounds();
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds;
            }
        } catch (RuntimeException ignored) {
        }
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        return new Rect(0, 0, Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels));
    }

    private static Bitmap scaleToDisplayCrisp(Bitmap source, int targetW, int targetH) {
        if (source == null || source.isRecycled() || targetW <= 0 || targetH <= 0) {
            return source;
        }
        int sw = source.getWidth();
        int sh = source.getHeight();
        if (sw <= 0 || sh <= 0) {
            return source;
        }
        if (sw == targetW && sh == targetH && source.getConfig() == Bitmap.Config.ARGB_8888) {
            return source;
        }
        float scale = Math.max((float) targetW / sw, (float) targetH / sh);
        int cropW = Math.max(1, Math.min(sw, Math.round(targetW / scale)));
        int cropH = Math.max(1, Math.min(sh, Math.round(targetH / scale)));
        int left = Math.max(0, (sw - cropW) / 2);
        int top = Math.max(0, (sh - cropH) / 2);
        try {
            Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            c.drawBitmap(source, new Rect(left, top, left + cropW, top + cropH),
                    new Rect(0, 0, targetW, targetH), p);
            return out;
        } catch (OutOfMemoryError | RuntimeException ignored) {
            return source;
        }
    }

    private static float sampleEffectiveWallpaperLuminance(
            Bitmap bmp, ColorMatrix cm, int scrimColor, boolean topBand) {
        if (bmp == null || bmp.isRecycled()) {
            return 0f;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) {
            return 0f;
        }
        float[] m = cm != null ? cm.getArray() : null;
        float sa = Color.alpha(scrimColor) / 255f;
        float sr = Color.red(scrimColor);
        float sg = Color.green(scrimColor);
        float sb = Color.blue(scrimColor);
        int yStart = topBand ? 0 : Math.max(0, Math.round(h * 0.86f));
        int yEnd = topBand ? Math.max(1, Math.round(h * 0.14f)) : h;
        int cols = 12;
        int rows = 4;
        double totalLuma = 0d;
        int count = 0;
        for (int rIdx = 0; rIdx < rows; rIdx++) {
            int y = Math.min(h - 1, yStart + Math.round((yEnd - yStart) * (rIdx + 0.5f) / rows));
            for (int cIdx = 0; cIdx < cols; cIdx++) {
                int x = Math.min(w - 1, Math.round(w * (cIdx + 0.5f) / cols));
                int pixel = bmp.getPixel(x, y);
                float pr = Color.red(pixel);
                float pg = Color.green(pixel);
                float pb = Color.blue(pixel);
                if (m != null && m.length >= 20) {
                    float tr = m[0] * pr + m[1] * pg + m[2] * pb + m[4];
                    float tg = m[5] * pr + m[6] * pg + m[7] * pb + m[9];
                    float tb = m[10] * pr + m[11] * pg + m[12] * pb + m[14];
                    pr = Math.max(0f, Math.min(255f, tr));
                    pg = Math.max(0f, Math.min(255f, tg));
                    pb = Math.max(0f, Math.min(255f, tb));
                }
                float fr = pr * (1f - sa) + sr * sa;
                float fg = pg * (1f - sa) + sg * sa;
                float fb = pb * (1f - sa) + sb * sa;
                totalLuma += Color.luminance(Color.rgb(
                        Math.round(Math.max(0f, Math.min(255f, fr))),
                        Math.round(Math.max(0f, Math.min(255f, fg))),
                        Math.round(Math.max(0f, Math.min(255f, fb)))));
                count++;
            }
        }
        return count > 0 ? (float) (totalLuma / count) : 0f;
    }

    private Bitmap loadSyncedWallpaper() {
        if (backgroundWallpaper != null && !backgroundWallpaper.isRecycled()) {
            return backgroundWallpaper;
        }
        Intent intent = getIntent();
        if (intent == null) {
            return null;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = 1;
        opts.inScaled = false;
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = null;
        String filePath = intent.getStringExtra(EXTRA_UI_WALLPAPER_FILE);
        if (filePath != null && !filePath.isEmpty()) {
            File file = new File(filePath);
            if (file.isFile() && file.canRead()) {
                try {
                    decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
                } catch (OutOfMemoryError | RuntimeException ignored) {
                }
            }
        }
        if (decoded == null) {
            String archivePath = intent.getStringExtra(EXTRA_UI_WALLPAPER_ARCHIVE);
            String entryName = intent.getStringExtra(EXTRA_UI_WALLPAPER_ENTRY);
            if (archivePath != null && entryName != null) {
                File file = new File(archivePath);
                if (file.isFile() && file.canRead()) {
                    try (ZipFile zip = new ZipFile(file)) {
                        ZipEntry entry = zip.getEntry(entryName);
                        if (entry != null) {
                            try (InputStream in = zip.getInputStream(entry)) {
                                decoded = BitmapFactory.decodeStream(in, null, opts);
                            }
                        }
                    } catch (IOException | OutOfMemoryError | RuntimeException ignored) {
                    }
                }
            }
        }
        if (decoded == null) {
            String asset = intent.getStringExtra(EXTRA_UI_WALLPAPER_ASSET);
            if (asset != null && !asset.isEmpty()) {
                try (InputStream in = getAssets().open(asset)) {
                    decoded = BitmapFactory.decodeStream(in, null, opts);
                } catch (IOException | OutOfMemoryError | RuntimeException ignored) {
                }
            }
        }
        if (decoded != null && !decoded.isRecycled()) {
            Rect display = resolveFullDisplayBounds();
            Bitmap prepared = scaleToDisplayCrisp(decoded, display.width(), display.height());
            if (prepared != decoded) {
                decoded.recycle();
            }
            backgroundWallpaper = prepared;
            return backgroundWallpaper;
        }
        return null;
    }

    private void applyEdgeToEdgeInsets() {
        if (toolbarHeader != null) {
            toolbarHeader.setPadding(ui.dp(16), ui.dp(10) + statusBarInset, ui.dp(16), ui.dp(8));
        }
        if (scrollBodyView != null) {
            scrollBodyView.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(24) + navBarInset);
        }
        if (cropFooterView != null) {
            cropFooterView.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12) + navBarInset);
        }
    }

    private FrameLayout wrapWithBackground(LinearLayout content, View backButton) {
        FrameLayout rootContainer = new FrameLayout(this);
        Intent intent = getIntent();
        int bgMode = intent != null ? intent.getIntExtra(EXTRA_UI_BG_MODE, 0) : 0;
        int cardColor = resolvedCardColor();
        lastLightStatusBars = !ui.dark;
        lastLightNavBars = !ui.dark;
        if (bgMode == 1 && intent != null && intent.hasExtra(EXTRA_UI_BG_COLOR)) {
            int solid = intent.getIntExtra(EXTRA_UI_BG_COLOR, ui.background);
            rootContainer.setBackgroundColor(solid);
            boolean lightBars = Color.luminance(solid) > 0.45f;
            lastLightStatusBars = lightBars;
            lastLightNavBars = lightBars;
            if (titleView != null) {
                titleView.setTextColor(lightBars ? 0xff191c2e : Color.WHITE);
            }
        } else if (bgMode == 2) {
            rootContainer.setBackgroundColor(ui.background);
            Bitmap bmp = loadSyncedWallpaper();
            if (bmp != null && !bmp.isRecycled()) {
                WallpaperBackdropView wallpaperView = new WallpaperBackdropView(this);
                wallpaperView.setImageBitmap(bmp);
                int brightness = intent.getIntExtra(EXTRA_UI_BRIGHTNESS, 100);
                int contrast = intent.getIntExtra(EXTRA_UI_CONTRAST, 100);
                int saturation = intent.getIntExtra(EXTRA_UI_SATURATION, 100);
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(saturation / 100f);
                float cScale = contrast / 100f;
                float bScale = brightness / 100f;
                float factor = cScale * bScale;
                float offset = (1f - cScale) * 127.5f * bScale;
                cm.postConcat(new ColorMatrix(new float[]{
                        factor, 0, 0, 0, offset,
                        0, factor, 0, 0, offset,
                        0, 0, factor, 0, offset,
                        0, 0, 0, 1, 0}));
                wallpaperView.setColorFilter(new ColorMatrixColorFilter(cm));
                float blurDp = intent.getFloatExtra(EXTRA_UI_BLUR_DP, 0f);
                float blurPx = ui.dpF(blurDp);
                if (blurPx > 0.5f) {
                    wallpaperView.setRenderEffect(RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
                }
                rootContainer.addView(wallpaperView, new FrameLayout.LayoutParams(-1, -1));
                int scrimColor = ui.dark ? 0x6614151e : 0x44f4f5f9;
                View scrim = new View(this);
                scrim.setBackgroundColor(scrimColor);
                rootContainer.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
                lastLightStatusBars = sampleEffectiveWallpaperLuminance(bmp, cm, scrimColor, true) > 0.48f;
                lastLightNavBars = sampleEffectiveWallpaperLuminance(bmp, cm, scrimColor, false) > 0.48f;
                if (titleView != null) {
                    titleView.setTextColor(lastLightStatusBars ? 0xff191c2e : Color.WHITE);
                }
            }
        } else {
            rootContainer.setBackgroundColor(ui.background);
            if (titleView != null) {
                titleView.setTextColor(ui.primary);
            }
        }
        rootContainer.addView(content, new FrameLayout.LayoutParams(-1, -1));
        ui.styleCards(cardColor);
        if (backButton != null) {
            backButton.setBackground(ui.shape(cardColor, 20));
        }
        rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets topInsets = insets.getInsets(
                    WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            Insets bottomInsets = insets.getInsets(WindowInsets.Type.navigationBars());
            statusBarInset = topInsets.top;
            navBarInset = bottomInsets.bottom;
            applyEdgeToEdgeInsets();
            return insets;
        });
        applyEdgeToEdgeInsets();
        rootContainer.requestApplyInsets();
        return rootContainer;
    }

    private void applySyncedWindowBars() {
        ui.styleEdgeToEdgeBars(lastLightStatusBars, lastLightNavBars);
    }

    private static final class WallpaperBackdropView extends View {
        private final Paint bitmapPaint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();
        private Bitmap bitmap;

        WallpaperBackdropView(android.content.Context context) {
            super(context);
        }

        void setImageBitmap(Bitmap bmp) {
            bitmap = bmp;
            invalidate();
        }

        void setColorFilter(android.graphics.ColorFilter filter) {
            bitmapPaint.setColorFilter(filter);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Bitmap bmp = bitmap;
            if (bmp == null || bmp.isRecycled()) {
                return;
            }
            int vw = getWidth();
            int vh = getHeight();
            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            if (vw <= 0 || vh <= 0 || bw <= 0 || bh <= 0) {
                return;
            }
            float scale = Math.max((float) vw / bw, (float) vh / bh);
            int insetX = Math.max(0, (bw - Math.round(vw / scale)) / 2);
            int insetY = Math.max(0, (bh - Math.round(vh / scale)) / 2);
            srcRect.set(insetX, insetY, bw - insetX, bh - insetY);
            dstRect.set(0, 0, vw, vh);
            canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint);
        }
    }

    private int drawableRes(String name) {
        return getResources().getIdentifier(name, "drawable", getPackageName());
    }

    private View buildBackButton() {
        int res = drawableRes("settings_icon_back");
        if (res != 0) {
            ImageButton back = new ImageButton(this);
            back.setImageResource(res);
            back.setImageTintList(ColorStateList.valueOf(ui.primary));
            back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            back.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
            back.setBackground(ui.shape(resolvedCardColor(), 20));
            back.setElevation(ui.dp(3));
            back.setContentDescription("返回");
            back.setOnClickListener(v -> onBackPressed());
            return back;
        }
        Button back = ui.action("‹", this::onBackPressed);
        back.setContentDescription("返回");
        back.setGravity(Gravity.CENTER);
        back.setBackground(ui.shape(resolvedCardColor(), 20));
        back.setElevation(ui.dp(3));
        return back;
    }

    private ImageView rightIcon(String drawableName, int sizeDp) {
        int res = drawableRes(drawableName);
        if (res == 0) {
            return null;
        }
        ImageView icon = new ImageView(this);
        icon.setImageResource(res);
        icon.setImageTintList(ColorStateList.valueOf(ui.secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp));
        lp.setMarginStart(ui.dp(6));
        icon.setLayoutParams(lp);
        return icon;
    }

    private LinearLayout paddedRow(int verticalDp) {
        LinearLayout row = ui.horizontal();
        row.setPadding(ui.dp(6), ui.dp(verticalDp), ui.dp(6), ui.dp(verticalDp));
        row.setMinimumHeight(ui.dp(50));
        return row;
    }

    private TextView secondaryNote(String text) {
        TextView note = ui.text(text, 12.5f, ui.secondary);
        note.setPadding(0, ui.dp(3), 0, 0);
        note.setMaxLines(2);
        note.setEllipsize(TextUtils.TruncateAt.END);
        return note;
    }

    private View addActionRow(LinearLayout card, String label, String note, boolean withDivider, Runnable onClick) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 16, ui.primary));
        if (note != null && !note.isEmpty()) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView chevron = rightIcon("settings_icon_chevron_right", 18);
        if (chevron != null) {
            row.addView(chevron);
        }
        row.setOnClickListener(v -> onClick.run());
        wrapper.addView(row);
        card.addView(wrapper);
        return wrapper;
    }

    private LinearLayout page(String title, View backButton) {
        LinearLayout root = ui.column();
        titleView = ui.text(title, 20, ui.primary);
        toolbarHeader = ui.toolbar(titleView, backButton);
        root.addView(toolbarHeader);
        return root;
    }

    private void showSettings() {
        cropFooterView = null;
        View backButton = buildBackButton();
        LinearLayout root = page(logo ? "自定义锁屏 Logo" : "自定义锁屏手机图案", backButton);
        LinearLayout body = ui.body();
        scrollBodyView = body;
        LinearLayout visibility = ui.group(body);
        LinearLayout switchRow = paddedRow(12);
        switchRow.setBackground(ui.ripple(14));
        LinearLayout switchTexts = ui.column();
        switchTexts.addView(ui.text(logo ? "启用 Logo 显示" : "启用手机图案显示", 16, ui.primary));
        switchTexts.addView(secondaryNote(logo ? "关闭后隐藏 OPPO 与洛天依标识" : "应用于雪景、极光与紫境，Q 版保持原样"));
        switchRow.addView(switchTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        show = new Switch(this);
        ui.styleSwitchColors(show);
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(-2, -2);
        toggleLp.setMarginStart(ui.dp(12));
        show.setOnCheckedChangeListener((view, checked) -> {
            if (syncing || closeIfManaged()) {
                return;
            }
            int flag = logo ? SHOW_LOGO : SHOW_PHONE;
            int current = flags(options);
            int next = checked ? current | flag : current & ~flag;
            if (!save(this, options.edit().putInt(DISPLAY_FLAGS, next))) {
                syncing = true;
                show.setChecked(!checked);
                syncing = false;
                toast("显示设置保存失败。");
            }
            updateSettings();
        });
        switchRow.addView(show, toggleLp);
        switchRow.setOnClickListener(v -> show.toggle());
        visibility.addView(switchRow);

        actions = ui.column();
        body.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout card = ui.group(actions);
        boolean firstRow = true;
        if (logo) {
            LinearLayout presetRow = paddedRow(12);
            presetRow.setBackground(ui.ripple(14));
            presetRow.addView(ui.text("选择预设 Logo", 16, ui.primary), new LinearLayout.LayoutParams(0, -2, 1f));
            selectPresetValue = ui.text("", 14, ui.secondary);
            selectPresetValue.setSingleLine(true);
            selectPresetValue.setEllipsize(TextUtils.TruncateAt.END);
            selectPresetValue.setGravity(Gravity.END);
            LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-2, -2);
            valLp.setMarginStart(ui.dp(10));
            presetRow.addView(selectPresetValue, valLp);
            ImageView unfold = rightIcon("settings_icon_unfold", 16);
            if (unfold != null) {
                presetRow.addView(unfold);
            }
            presetRow.setOnClickListener(this::chooseLogo);
            card.addView(presetRow);
            selectPresetRow = presetRow;
            firstRow = false;
        }
        addActionRow(card, logo ? "选择 Logo 图片" : "选择手机背面图", null, !firstRow, () -> pick(PICK_IMAGE));
        if (!logo) {
            addActionRow(card, "选择任意图片", null, true, () -> pick(PICK_FREE_IMAGE));
        }
        restoreWrapper = addActionRow(card, logo ? "恢复原版 Logo" : "恢复原版手机图案", null, true, this::restoreOriginal);

        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setBackground(ui.shape(0xff343751, 16));
        preview.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        preview.setContentDescription("已应用图案预览");
        LinearLayout previewCard = ui.group(actions);
        previewCard.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        previewCard.addView(preview, new LinearLayout.LayoutParams(-1, ui.dp(logo ? 90 : 224)));
        previewCard.setVisibility(View.GONE);

        root.addView(ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(wrapWithBackground(root, backButton));
        applySyncedWindowBars();
        updateSettings();
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener settingsChanged = (prefs, key) -> {
        if (crop == null && !saving) {
            updateSettings();
        }
    };

    @Override
    protected void onStart() {
        super.onStart();
        if (closeIfManaged()) {
            return;
        }
        if (LockArtworkOwner.MAIN_PACKAGE.equals(getPackageName())) {
            artworkPackages = LockArtworkOwner.watchStandalone(this, installed -> {
                if (installed) {
                    finish();
                }
            });
        }
        options.registerOnSharedPreferenceChangeListener(settingsChanged);
        if (crop == null) {
            updateSettings();
        }
    }

    @Override
    protected void onStop() {
        if (artworkPackages != null) {
            unregisterReceiver(artworkPackages);
            artworkPackages = null;
        }
        if (options != null) {
            options.unregisterOnSharedPreferenceChangeListener(settingsChanged);
        }
        super.onStop();
    }

    private boolean closeIfManaged() {
        if (!LockArtworkOwner.isManagedByStandalone(this)) {
            return false;
        }
        finish();
        return true;
    }

    private void updateSettings() {
        int current = flags(options);
        syncing = true;
        show.setChecked((current & (logo ? SHOW_LOGO : SHOW_PHONE)) != 0);
        syncing = false;
        actions.setVisibility(show.isChecked() ? View.VISIBLE : View.GONE);
        String currentLogo = activeLogo(options);
        boolean uploaded = logo ? UPLOAD.equals(currentLogo) : (current & CUSTOM_PHONE) != 0;
        String slot = logo ? LOGO : (current & FLAT_PHONE_ART) != 0 ? FREE_IMAGE : PHONE;
        Bitmap image = uploaded ? BitmapFactory.decodeFile(artwork(this, slot).getPath()) : null;
        preview.setContentDescription(logo ? "已启用 Logo 预览"
                : FREE_IMAGE.equals(slot) ? "已启用任意图片预览" : "已启用手机背面图预览");
        if (logo) {
            if (selectPresetValue != null) {
                selectPresetValue.setText(currentLogo.isEmpty() ? "原版 OPPO"
                        : UPLOAD.equals(currentLogo) ? "已上传图案" : currentLogo);
            }
            if (BRANDS.contains(currentLogo)) {
                image = LockLogoPreset.load(this, getPackageName(), currentLogo);
            }
        }
        if (restoreWrapper != null) {
            restoreWrapper.setVisibility((logo ? !currentLogo.isEmpty() : uploaded) ? View.VISIBLE : View.GONE);
        }
        preview.setImageBitmap(image);
        ((View) preview.getParent()).setVisibility(image == null ? View.GONE : View.VISIBLE);
    }

    private void chooseLogo(View anchor) {
        String[] names = BRANDS.toArray(new String[0]);
        int selected = BRANDS.indexOf(activeLogo(options));
        ui.showChoicePopup(anchor, names, selected, null, index -> {
            if (closeIfManaged()) {
                return;
            }
            if (save(this, options.edit().putString(ACTIVE_LOGO, names[index]))) {
                updateSettings();
            } else {
                toast("预设保存失败。");
            }
        });
    }

    private void restoreOriginal() {
        if (closeIfManaged()) {
            return;
        }
        SharedPreferences.Editor edit = options.edit();
        if (logo) {
            edit.putString(ACTIVE_LOGO, "");
        } else {
            edit.putInt(DISPLAY_FLAGS, flags(options) & ~(CUSTOM_PHONE | FLAT_PHONE_ART));
        }
        if (save(this, edit)) {
            updateSettings();
        } else {
            toast("恢复原版失败。");
        }
    }

    private void pick(int request) {
        if (closeIfManaged() || reading || saving) {
            return;
        }
        Intent select = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(select, request);
        } catch (ActivityNotFoundException missingDocuments) {
            select.setAction(Intent.ACTION_GET_CONTENT);
            try {
                startActivityForResult(select, request);
            } catch (ActivityNotFoundException missingPicker) {
                toast("设备上没有可用的图片选择器。");
            }
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (!closeIfManaged() && (request == PICK_IMAGE || request == PICK_FREE_IMAGE) && result == RESULT_OK
                && data != null && data.getData() != null) {
            loadCrop(data.getData(), request == PICK_FREE_IMAGE, null);
        }
    }

    private void loadCrop(Uri source, boolean free, float[] position) {
        draft = source;
        draftFree = free && !logo;
        reading = true;
        FILES.execute(() -> {
            try {
                Bitmap image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), source),
                        (decoder, info, input) -> {
                            Size size = info.getSize();
                            int longest = Math.max(size.getWidth(), size.getHeight());
                            if (longest > 3200) {
                                decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * 3200f / longest)),
                                        Math.max(1, Math.round(size.getHeight() * 3200f / longest)));
                            }
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || draft != source) {
                        image.recycle();
                        return;
                    }
                    reading = false;
                    showCrop(image, position);
                });
            } catch (IOException | RuntimeException error) {
                Log.w("NotificationGlass", "Lock artwork could not be opened", error);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && draft == source) {
                        reading = false;
                        draft = null;
                        toast("无法读取选中的图片。");
                    }
                });
            }
        });
    }

    private void showCrop(Bitmap source, float[] position) {
        scrollBodyView = null;
        View backButton = buildBackButton();
        LinearLayout root = page(logo ? "裁切锁屏 Logo" : draftFree ? "裁切任意图片" : "裁切手机背面图", backButton);
        String guidance = logo ? "拖动图片定位，双指缩放。白框内将被保存。"
                : "拖动定位，双指缩放。空白区域保持透明。";
        TextView instructions = ui.text(guidance, 13, ui.secondary);
        instructions.setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(10));
        root.addView(instructions);
        int width = logo ? LOGO_WIDTH : draftFree ? FREE_IMAGE_SIZE : PHONE_WIDTH;
        int height = logo ? LOGO_HEIGHT : draftFree ? FREE_IMAGE_SIZE : PHONE_HEIGHT;
        crop = new Crop(source, width, height, position);
        root.addView(crop, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout footer = ui.horizontal();
        footer.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(12));
        cropFooterView = footer;
        Button cancel = ui.action("取消", this::onBackPressed);
        cancel.setGravity(Gravity.CENTER);
        footer.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
        Button apply = ui.action("保存并启用", () -> persistCrop(footer));
        apply.setGravity(Gravity.CENTER);
        apply.setTextColor(ui.accent);
        apply.setBackground(ui.shape(ui.selection, 16));
        footer.addView(apply, new LinearLayout.LayoutParams(0, -2, 2));
        root.addView(footer);
        setContentView(wrapWithBackground(root, backButton));
        applySyncedWindowBars();
        if (getIntent() != null && getIntent().getIntExtra(EXTRA_UI_BG_MODE, 0) != 0) {
            instructions.setTextColor(lastLightStatusBars ? 0xff49506a : 0xd8ffffff);
            cancel.setTextColor(lastLightNavBars ? 0xff191c2e : Color.WHITE);
        }
    }

    private void persistCrop(LinearLayout footer) {
        if (closeIfManaged() || saving || crop == null || crop.getHeight() == 0 || crop.frame.isEmpty()) {
            return;
        }
        Bitmap image = crop.output();
        boolean free = draftFree;
        saving = true;
        crop.setEnabled(false);
        for (int i = 0; i < footer.getChildCount(); i++) {
            footer.getChildAt(i).setEnabled(false);
        }
        FILES.execute(() -> {
            boolean saved = writeCrop(image, free);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                saving = false;
                if (saved) {
                    closeCrop();
                    toast("图案已保存并启用。");
                } else {
                    crop.setEnabled(true);
                    for (int i = 0; i < footer.getChildCount(); i++) {
                        footer.getChildAt(i).setEnabled(true);
                    }
                    toast("图案保存失败，可重试。");
                }
            });
        });
    }

    private boolean writeCrop(Bitmap image, boolean free) {
        AtomicFile file = new AtomicFile(artwork(this, logo ? LOGO : free ? FREE_IMAGE : PHONE));
        FileOutputStream output = null;
        try {
            if (LockArtworkOwner.isManagedByStandalone(this)) {
                return false;
            }
            output = file.startWrite();
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                throw new IOException("PNG write failed");
            }
            output.getFD().sync();
            file.finishWrite(output);
            output = null;
            BitmapFactory.Options stored = new BitmapFactory.Options();
            stored.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getBaseFile().getPath(), stored);
            if (stored.outWidth != image.getWidth() || stored.outHeight != image.getHeight()) {
                return false;
            }
            SharedPreferences.Editor edit = options.edit();
            if (logo) {
                edit.putString(ACTIVE_LOGO, UPLOAD).putInt(DISPLAY_FLAGS, flags(options) | SHOW_LOGO);
            } else {
                int imported = (flags(options) | CUSTOM_PHONE | SHOW_PHONE) & ~FLAT_PHONE_ART;
                edit.putInt(DISPLAY_FLAGS, free ? imported | FLAT_PHONE_ART : imported);
            }
            return save(this, edit);
        } catch (IOException | RuntimeException error) {
            file.failWrite(output);
            Log.w("NotificationGlass", "Lock artwork could not be saved", error);
            return false;
        } finally {
            image.recycle();
        }
    }

    private void closeCrop() {
        draft = null;
        crop = null;
        showSettings();
    }

    @Override
    public void onBackPressed() {
        if (saving) {
            return;
        }
        if (crop != null) {
            closeCrop();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (!saving) {
            state.putParcelable(DRAFT_URI, draft);
            state.putBoolean(DRAFT_FREE, draftFree);
        }
        if (!saving && crop != null && !crop.frame.isEmpty()) {
            state.putFloatArray(CROP_POSITION, crop.position());
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private final class Crop extends View {
        private final Bitmap source;
        private final int outputWidth;
        private final int outputHeight;
        private final float[] initial;
        private final RectF frame = new RectF();
        private final RectF destination = new RectF();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final ScaleGestureDetector gestures;
        private float defaultScale;
        private float minimum;
        private float maximum;
        private float scale;
        private float left;
        private float top;
        private float lastX;
        private float lastY;

        Crop(Bitmap source, int outputWidth, int outputHeight, float[] initial) {
            super(LockArtworkActivity.this);
            this.source = source;
            this.outputWidth = outputWidth;
            this.outputHeight = outputHeight;
            this.initial = initial;
            setContentDescription("裁切图片预览");
            gestures = new ScaleGestureDetector(getContext(), new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    float next = Math.max(minimum, Math.min(maximum, scale * detector.getScaleFactor()));
                    float x = detector.getFocusX();
                    float y = detector.getFocusY();
                    left = x - (x - left) * next / scale;
                    top = y - (y - top) * next / scale;
                    scale = next;
                    clamp();
                    return true;
                }
            });
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            float[] position = frame.isEmpty() ? initial : position();
            float availableWidth = Math.max(1, w - ui.dp(24));
            float availableHeight = Math.max(1, h - ui.dp(24));
            float ratio = (float) outputWidth / outputHeight;
            float width = Math.min(availableWidth, availableHeight * ratio);
            float height = width / ratio;
            frame.set((w - width) / 2, (h - height) / 2, (w + width) / 2, (h + height) / 2);
            float horizontal = width / source.getWidth();
            float vertical = height / source.getHeight();
            float cover = Math.max(horizontal, vertical);
            float fit = Math.min(horizontal, vertical);
            defaultScale = draftFree ? fit : cover;
            minimum = logo ? cover : fit / 4f;
            maximum = cover * 8f;
            scale = Math.max(minimum, Math.min(maximum, defaultScale * (position == null ? 1f : position[0])));
            left = frame.centerX() - source.getWidth() * scale * (position == null ? .5f : position[1]);
            top = frame.centerY() - source.getHeight() * scale * (position == null ? .5f : position[2]);
            clamp();
        }

        private float[] position() {
            return new float[]{scale / defaultScale, (frame.centerX() - left) / destination.width(),
                    (frame.centerY() - top) / destination.height()};
        }

        private void clamp() {
            float width = source.getWidth() * scale;
            float height = source.getHeight() * scale;
            left = clampAxis(left, frame.left, frame.right - width);
            top = clampAxis(top, frame.top, frame.bottom - height);
            destination.set(left, top, left + width, top + height);
            invalidate();
        }

        private float clampAxis(float position, float frameStart, float oppositeEdge) {
            return Math.max(Math.min(frameStart, oppositeEdge), Math.min(Math.max(frameStart, oppositeEdge), position));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xff242428);
            paint.setStyle(Paint.Style.FILL);
            if (!logo) {
                int clipped = canvas.save();
                canvas.clipRect(frame);
                canvas.drawColor(0xff484956);
                paint.setColor(0xff575868);
                int cell = Math.max(1, ui.dp(12));
                for (int y = 0; y * cell < frame.height(); y++) {
                    for (int x = y % 2; x * cell < frame.width(); x += 2) {
                        float l = frame.left + x * cell;
                        float t = frame.top + y * cell;
                        canvas.drawRect(l, t, l + cell, t + cell, paint);
                    }
                }
                canvas.restoreToCount(clipped);
            }
            paint.setAlpha(255);
            canvas.drawBitmap(source, null, destination, paint);
            int saved = canvas.save();
            canvas.clipOutRect(frame);
            canvas.drawColor(0xa5000000);
            canvas.restoreToCount(saved);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(ui.dp(1));
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRect(frame, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isEnabled()) {
                return false;
            }
            gestures.onTouchEvent(event);
            int action = event.getActionMasked();
            int pointer = action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0 ? 1 : 0;
            float x = event.getX(pointer);
            float y = event.getY(pointer);
            if (action == MotionEvent.ACTION_MOVE && !gestures.isInProgress() && event.getPointerCount() == 1) {
                left += x - lastX;
                top += y - lastY;
                clamp();
            } else if (action == MotionEvent.ACTION_UP) {
                performClick();
            }
            lastX = x;
            lastY = y;
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }

        Bitmap output() {
            Bitmap result = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            canvas.scale(outputWidth / frame.width(), outputHeight / frame.height());
            canvas.translate(-frame.left, -frame.top);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawBitmap(source, null, destination, paint);
            return result;
        }
    }
}
