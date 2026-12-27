package io.github.notificationglass;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Random;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class OtaCardTheme implements View.OnAttachStateChangeListener {
    private static final String ACTIVITY = "com.oplus.settings.OplusSettingsActivity$DeviceInfoSettingsActivity";
    private static final String BINDING = OtaCardTheme.class.getName();
    private static final String ART_ASSET = "art/ota-card.jpg";
    private static final String NO_PHONE_ART_ASSET = "art/no-phone/ota-card.jpg";
    private static Bitmap cachedArtwork;
    private static Bitmap cachedNoPhoneArtwork;

    static void install(ClassLoader loader) throws ReflectiveOperationException {
        try {
            GlassModule.addHook(new ArrayList<>(),
                    GlassModule.exact(Instrumentation.class, "callActivityOnResume", Activity.class),
                    resumeHook(true));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
            GlassModule.addHook(new ArrayList<>(), GlassModule.exact(Activity.class, "onResume"), resumeHook(false));
        }
        try {
            Class<?> recycler = GlassModule.load(loader, "androidx.recyclerview.widget.RecyclerView");
            XposedBridge.hookMethod(GlassModule.exact(recycler, "onChildAttachedToWindow", View.class),
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.hasThrowable() || !(param.args[0] instanceof View child)) return;
                            OtaCardTheme binding = bindingFor(child.getRootView());
                            if (binding != null && binding.enabled) {
                                binding.decor.removeCallbacks(binding.refreshCard);
                                binding.decor.post(binding.refreshCard);
                            }
                        }
                    });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            XposedBridge.log(unavailable);
        }
    }

    private static XC_MethodHook resumeHook(boolean instrumentation) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable()) return;
                Object target = param.thisObject;
                if (instrumentation) {
                    if (param.args == null || param.args.length == 0) return;
                    target = param.args[0];
                }
                if (!(target instanceof Activity activity) || !ACTIVITY.equals(activity.getClass().getName())
                        || activity.isFinishing() || activity.isDestroyed() || activity.getWindow() == null) {
                    return;
                }
                View decor = activity.getWindow().getDecorView();
                OtaCardTheme binding = bindingFor(decor);
                if (binding == null) {
                    binding = new OtaCardTheme(decor);
                    // The attach listener owns the binding. Do not retain its decor via the Xposed field table.
                    XposedHelpers.setAdditionalInstanceField(decor, BINDING, new WeakReference<>(binding));
                    decor.addOnAttachStateChangeListener(binding);
                }
                if (decor.isAttachedToWindow()) {
                    binding.onViewAttachedToWindow(decor);
                }
            }
        };
    }

    private static OtaCardTheme bindingFor(View decor) {
        Object value = XposedHelpers.getAdditionalInstanceField(decor, BINDING);
        return value instanceof WeakReference<?> ref && ref.get() instanceof OtaCardTheme binding ? binding : null;
    }

    private final View decor;
    private final Runnable refreshCard = this::updateCard;
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::updateCard;
    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            refreshSettings();
        }
    };

    private boolean attached;
    private boolean enabled;
    private boolean phoneArt = true;
    private boolean renderedPhoneArt = true;
    private boolean artworkUnavailable;
    private TextureView video;
    private int originalVideoVisibility;
    private View topBackground;
    private int originalTopBackgroundVisibility;
    private FrameLayout artworkClip;
    private boolean originalClipToOutline;
    private OtaCardArtworkView illustration;
    private TextView buildNumber;
    private float originalShadowRadius;
    private float originalShadowDx;
    private float originalShadowDy;
    private int originalShadowColor;

    private OtaCardTheme(View decor) {
        this.decor = decor;
    }

    @Override
    public void onViewAttachedToWindow(View v) {
        if (attached) {
            refreshSettings();
            return;
        }
        attached = true;
        ContentResolver resolver = decor.getContext().getContentResolver();
        try {
            resolver.registerContentObserver(ThemePreferences.otaCardUri(), false, observer);
            resolver.registerContentObserver(ThemePreferences.phoneArtUri(), false, observer);
            resolver.registerContentObserver(ThemePreferences.moduleUri(), false, observer);
            resolver.registerContentObserver(ThemePreferences.scopesUri(), false, observer);
            resolver.registerContentObserver(RenderOptions.uri(), false, observer);
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
        refreshSettings();
    }

    @Override
    public void onViewDetachedFromWindow(View v) {
        if (!attached) return;
        attached = false;
        try {
            decor.getContext().getContentResolver().unregisterContentObserver(observer);
        } catch (RuntimeException unavailable) {
            XposedBridge.log(unavailable);
        }
        setEnabled(false);
    }

    private void setEnabled(boolean active) {
        if (enabled == active) return;
        enabled = active;
        ViewTreeObserver tree = decor.getViewTreeObserver();
        if (active) {
            tree.addOnGlobalLayoutListener(layoutListener);
        } else {
            if (tree.isAlive()) tree.removeOnGlobalLayoutListener(layoutListener);
            decor.removeCallbacks(refreshCard);
            restoreCard();
        }
    }

    private void refreshSettings() {
        if (!attached || !decor.isAttachedToWindow()) return;
        Context context = decor.getContext();
        setEnabled(ThemePreferences.modificationsEnabled(context) && ThemePreferences.readOtaCard(context));
        if (!enabled) return;
        phoneArt = ThemePreferences.readPhoneArt(context);
        artworkUnavailable = false;
        updateCard();
    }

    private void updateCard() {
        if (!enabled || !decor.isAttachedToWindow()) {
            restoreCard();
            return;
        }
        View card = findView(decor, "about_device_top_video_card");
        if (card == null || !(card.getParent() instanceof ViewGroup cardContainer)
                || !(findView(card, "about_device_video_clip_container") instanceof FrameLayout clip)
                || !(findView(clip, "about_device_top_video_bg") instanceof TextureView nativeVideo)
                || nativeVideo.getParent() != clip || !nativeVideo.isAttachedToWindow()) {
            restoreCard();
            return;
        }
        if (video != nativeVideo || illustration == null || illustration.getParent() != clip
                || renderedPhoneArt != phoneArt) {
            restoreCard();
            if (artworkUnavailable) {
                return;
            }
            Bitmap bitmap = loadArtwork(clip.getContext(), phoneArt);
            if (bitmap == null) {
                artworkUnavailable = true;
                return;
            }
            illustration = new OtaCardArtworkView(clip.getContext(), bitmap);
            renderedPhoneArt = phoneArt;
            artworkClip = clip;
            originalClipToOutline = clip.getClipToOutline();
            clip.setClipToOutline(true);
            clip.addView(illustration,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            video = nativeVideo;
            originalVideoVisibility = nativeVideo.getVisibility();
        }
        View nativeTopBackground = findView(card, "about_device_top_bg");
        if (topBackground != nativeTopBackground) {
            restoreTopBackground();
            topBackground = nativeTopBackground;
            if (topBackground != null) {
                originalTopBackgroundVisibility = topBackground.getVisibility();
            }
        }
        if (topBackground != null && topBackground.getVisibility() == View.VISIBLE) {
            topBackground.setVisibility(View.INVISIBLE);
        }
        if (video.getVisibility() == View.VISIBLE) {
            video.setVisibility(View.INVISIBLE);
        }
        View labelArea = findView(cardContainer, "lin_center");
        View logo = findView(labelArea, "coloros_logo");
        View version = findView(labelArea, "model_build_number");
        setBuildNumber(version instanceof TextView text ? text : null);
        illustration.alignScrim(logo, buildNumber);
    }

    private void setBuildNumber(TextView label) {
        if (buildNumber != label) {
            if (buildNumber != null) {
                buildNumber.setShadowLayer(originalShadowRadius, originalShadowDx, originalShadowDy, originalShadowColor);
            }
            buildNumber = label;
            if (label != null) {
                originalShadowRadius = label.getShadowRadius();
                originalShadowDx = label.getShadowDx();
                originalShadowDy = label.getShadowDy();
                originalShadowColor = label.getShadowColor();
            }
        }
        if (label != null) {
            float density = label.getResources().getDisplayMetrics().density;
            int color = 0xb006142d;
            if (label.getShadowRadius() != 2.5f * density || label.getShadowDx() != 0f
                    || label.getShadowDy() != density || label.getShadowColor() != color) {
                label.setShadowLayer(2.5f * density, 0f, density, color);
            }
        }
    }

    private void restoreCard() {
        if (illustration != null) {
            if (illustration.getParent() instanceof ViewGroup parent) {
                parent.removeView(illustration);
            }
            illustration = null;
        }
        if (artworkClip != null) {
            artworkClip.setClipToOutline(originalClipToOutline);
            artworkClip = null;
        }
        if (video != null) {
            video.setVisibility(originalVideoVisibility);
            video = null;
        }
        restoreTopBackground();
        setBuildNumber(null);
    }

    private void restoreTopBackground() {
        if (topBackground != null) {
            topBackground.setVisibility(originalTopBackgroundVisibility);
            topBackground = null;
        }
    }

    private static View findView(View root, String entryName) {
        if (root == null) {
            return null;
        }
        if (root.getId() > 0) {
            try {
                if (entryName.equals(root.getResources().getResourceEntryName(root.getId()))) {
                    return root;
                }
            } catch (Resources.NotFoundException ignored) {
                // A generated view ID has no resource entry.
            }
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findView(group.getChildAt(i), entryName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Bitmap loadArtwork(Context context, boolean showPhone) {
        Bitmap cached = showPhone ? cachedArtwork : cachedNoPhoneArtwork;
        if (cached == null) {
            String asset = showPhone ? ART_ASSET : NO_PHONE_ART_ASSET;
            try (InputStream in = GlassModule.openModuleAsset(context, asset)) {
                cached = BitmapFactory.decodeStream(in);
                if (showPhone) {
                    cachedArtwork = cached;
                } else {
                    cachedNoPhoneArtwork = cached;
                }
            } catch (IOException | PackageManager.NameNotFoundException | RuntimeException unavailable) {
                XposedBridge.log(unavailable);
            }
        }
        return cached;
    }

    private static final class OtaCardArtworkView extends View {
        private static final double TURN = Math.PI * 2d;
        private static final int[] SNOW_COLORS = {0xffcfe8ff, Color.WHITE, 0xffffe0f0};

        private final Bitmap artwork;
        private final float density;
        private final long start = SystemClock.uptimeMillis();
        private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF imageBounds = new RectF();
        private final RadialGradient[] glows = new RadialGradient[SNOW_COLORS.length];
        private final RadialGradient scrim = new RadialGradient(0f, 0f, 1f,
                new int[]{0x42081535, 0x24081535, 0x00081535},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        private final Path star = new Path();
        private final Particle[] farSnow = new Particle[16];
        private final Particle[] midSnow = new Particle[42];
        private final Particle[] nearSnow = new Particle[65];
        private final int[] artworkLocation = new int[2];
        private final int[] labelLocation = new int[2];
        private float scrimX = 0.5f;
        private float scrimY = 0.36f;
        private float scrimRadiusY = 0.16f;

        OtaCardArtworkView(Context context, Bitmap artwork) {
            super(context);
            this.artwork = artwork;
            density = getResources().getDisplayMetrics().density;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            for (int i = 0; i < glows.length; i++) {
                int rgb = SNOW_COLORS[i] & 0x00ffffff;
                glows[i] = new RadialGradient(0f, 0f, 1f,
                        new int[]{0xff000000 | rgb, 0x46000000 | rgb, rgb},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            }
            star.moveTo(0f, -1f);
            star.lineTo(0.19f, -0.19f);
            star.lineTo(0.8f, 0f);
            star.lineTo(0.19f, 0.19f);
            star.lineTo(0f, 1f);
            star.lineTo(-0.19f, 0.19f);
            star.lineTo(-0.8f, 0f);
            star.lineTo(-0.19f, -0.19f);
            star.close();

            Random random = new Random(17);
            populate(farSnow, random, 6f, 15f, 0.012f, 0.028f);
            populate(midSnow, random, 1.8f, 4.2f, 0.023f, 0.05f);
            populate(nearSnow, random, 0.8f, 1.8f, 0.043f, 0.082f);
        }

        private void populate(Particle[] particles, Random random, float minRadius, float maxRadius,
                float minFall, float maxFall) {
            for (int i = 0; i < particles.length; i++) {
                particles[i] = new Particle(random.nextFloat(), random.nextFloat(),
                        (minRadius + random.nextFloat() * (maxRadius - minRadius)) * density,
                        minFall + random.nextFloat() * (maxFall - minFall),
                        random.nextFloat() * (float) TURN, 0.48f + random.nextFloat() * 0.7f,
                        random.nextInt(SNOW_COLORS.length));
            }
        }

        void alignScrim(View logo, View version) {
            View top = logo != null && logo.getHeight() > 0 ? logo : version;
            if (top == null || top.getHeight() == 0 || getWidth() == 0 || getHeight() == 0) {
                return;
            }
            getLocationInWindow(artworkLocation);
            top.getLocationInWindow(labelLocation);
            float x = (labelLocation[0] - artworkLocation[0] + top.getWidth() / 2f) / getWidth();
            int topY = labelLocation[1] - artworkLocation[1];
            View bottom = version != null && version.getHeight() > 0 ? version : top;
            bottom.getLocationInWindow(labelLocation);
            int bottomY = labelLocation[1] - artworkLocation[1] + bottom.getHeight();
            scrimX = x;
            scrimY = (topY + bottomY) * 0.5f / getHeight();
            scrimRadiusY = Math.max(0.13f, (bottomY - topY) * 0.8f / getHeight());
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            postInvalidateOnAnimation();
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            postInvalidateOnAnimation();
        }

        @Override
        public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            if (isVisible) {
                postInvalidateOnAnimation();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            double seconds = (SystemClock.uptimeMillis() - start) / 1000d;
            double breath = 1d + 0.009d * (1d - Math.cos(seconds * TURN / 9d));
            float scale = Math.max((float) width / artwork.getWidth(), (float) height / artwork.getHeight())
                    * (float) breath;
            float halfWidth = artwork.getWidth() * scale / 2f;
            float halfHeight = artwork.getHeight() * scale / 2f;
            imageBounds.set(width / 2f - halfWidth, height / 2f - halfHeight,
                    width / 2f + halfWidth, height / 2f + halfHeight);
            canvas.drawBitmap(artwork, null, imageBounds, imagePaint);

            drawSnow(canvas, farSnow, seconds, 0.0015f, 0.026f, 0.16f, 0.46f);
            drawSnow(canvas, midSnow, seconds, 0.007f, 0.018f, 0.27f, 0.85f);
            drawSnow(canvas, nearSnow, seconds, 0.004f, 0.009f, 0.29f, 0.78f);
            paint.setShader(scrim);
            paint.setAlpha(255);
            canvas.save();
            canvas.translate(width * scrimX, height * scrimY);
            canvas.scale(width * 0.72f, height * scrimRadiusY);
            canvas.drawCircle(0f, 0f, 1f, paint);
            canvas.restore();
            paint.setShader(null);

            if (isAttachedToWindow() && getWindowVisibility() == VISIBLE && isShown()) {
                postInvalidateOnAnimation();
            }
        }

        private void drawSnow(Canvas canvas, Particle[] particles, double seconds,
                float drift, float sway, float minAlpha, float maxAlpha) {
            boolean far = particles == farSnow;
            boolean mid = particles == midSnow;
            for (int i = 0; i < particles.length; i++) {
                Particle p = particles[i];
                float radius = p.radius();
                float margin = radius * 2f + sway * getWidth();
                float x = wrap(p.x() + seconds * drift) * (getWidth() + 2f * margin) - margin
                        + (float) Math.sin(seconds * 0.63d + p.phase()) * sway * getWidth();
                float y = wrap(p.y() + seconds * p.fall()) * (getHeight() + 4f * radius) - 2f * radius;
                float twinkle = (float) (0.5d + 0.5d * Math.sin(seconds * p.pulse() + p.phase()));
                int alpha = Math.round(255f * (minAlpha + (maxAlpha - minAlpha) * twinkle));
                if (far || mid) {
                    paint.setShader(glows[p.color()]);
                    paint.setAlpha(alpha);
                    canvas.save();
                    canvas.translate(x, y);
                    canvas.scale(radius, radius);
                    canvas.drawCircle(0f, 0f, 1f, paint);
                    paint.setShader(null);
                    if (mid && i % 6 == 0) {
                        paint.setColor(SNOW_COLORS[p.color()]);
                        paint.setAlpha(alpha);
                        canvas.drawPath(star, paint);
                    } else if (mid) {
                        paint.setColor(Color.WHITE);
                        paint.setAlpha(alpha);
                        canvas.drawCircle(0f, 0f, 0.30f, paint);
                    }
                    canvas.restore();
                } else {
                    paint.setColor(Color.WHITE);
                    paint.setAlpha(alpha);
                    canvas.drawCircle(x, y, radius, paint);
                }
            }
        }

        private static float wrap(double value) {
            return (float) (value - Math.floor(value));
        }

        private record Particle(float x, float y, float radius, float fall, float phase, float pulse, int color) {}
    }
}
