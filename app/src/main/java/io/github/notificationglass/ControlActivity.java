package io.github.notificationglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ControlActivity extends Activity {
    static final String SYSTEM_UI = "com.android.systemui";
    static final String CONTROL = "io.github.themeenhancer.action.CONTROL_V3";
    static final String PERMISSION = "io.github.themeenhancer.permission.CONTROL";
    static final String STYLE = "style";
    static final String MODULE_ENABLED = "module_enabled";
    static final String MODULE_SCOPES = "module_scopes";
    static final String LOCK_SHORTCUTS = "lock_shortcuts";
    static final String QS_THEME = "qs_theme";
    static final String QS_SWITCH_FAILED = "控制中心样式未能切换";
    static final String ONGOING_SNOWFLAKES = "ongoing_snowflakes";
    static final String NOTIFICATION_DARK_SOLID = "notification_dark_solid";
    static final String DARK_THEME = "dark_theme";
    static final String VOLUME_STYLE = "volume_style";
    static final String POWER_SLIDER_STYLE = "power_slider_style";
    static final String QS_CORNER_RADIUS = "qs_corner_radius";
    static final String BANNER_SYNC = "banner_sync";
    static final String FLUID_CLOUD_GLASS = "fluid_cloud_glass";
    static final String LOCK_NOTIFICATION_GLASS = "lock_notification_glass";
    static final String FLUID_CLOUD_STYLE = "fluid_cloud_style";
    static final String LOCK_ISLAND_STYLE = "lock_island_style";
    static final String LOCK_FOLLOW = "lock_follow";
    static final String SHORTCUT_QUERY = "shortcut_query";
    static final String SHORTCUT_SIDE = "shortcut_side";
    static final String SHORTCUT_ACTION = "shortcut_action";
    static final String IMPORT_SHORTCUT_START = "import_shortcut_start";
    static final String IMPORT_SHORTCUT_END = "import_shortcut_end";
    static final String RESET_DEFAULTS = "reset_defaults";
    static final String SHORTCUT_START_VALUE = "shortcut_start_value";
    static final String SHORTCUT_END_VALUE = "shortcut_end_value";
    static final String SHORTCUT_PICTORIAL_AVAILABLE = "shortcut_pictorial_available";
    static final String FRAMEWORK_API = "framework_api";
    static final String MODULE_PATH = "module_path";
    static final String INVALID_SCOPES = "invalid_scopes";
    static final String CUSTOM_THEME_ACTIVE = "custom_theme_active";
    static final String CHIBI_CHARGE = "chibi_charge";
    static final String LOCK_PAGE_BG_SYNC = "lock_page_bg_sync";
    static final String LOCK_CARD_SHIFT = "lock_card_shift";
    static final String LOCK_BLANK_TAP_SWITCH = "lock_blank_tap_switch";
    static final String LOCK_BLANK_TAP_PAGES = "lock_blank_tap_pages";
    static final String LOCK_HIGH_REFRESH_RATE = "lock_high_refresh_rate";
    static final String LOCK_CYCLIC_SWIPE = "lock_cyclic_swipe";
    static final String LOCK_CUSTOM_PAGE = "lock_custom_page";
    static final String LOCK_CUSTOM_PAGE_BG_SYNC = "lock_custom_page_bg_sync";
    static final String LOCK_PANORAMIC_AOD = "lock_panoramic_aod";
    static final String LOCK_ENTRY_ANIMATION = "lock_entry_animation";
    static final String LOCK_WIDGET_STYLE_FOLLOW = "lock_widget_style_follow";
    static final String LOCK_SYSTEM_APPLY_GUARD = "lock_system_apply_guard";
    static final String APPLY_BUILTIN_THEME_PATH = "apply_builtin_theme_path";
    static final String BUILTIN_THEME_DIRECT_STARTED = "builtin_theme_direct_started";
    static final String BUILTIN_THEME_ERROR = "builtin_theme_error";
    static final String SYSTEM_LOCK_STYLE_ACTION = "system_lock_style_action";
    static final String SYSTEM_LOCK_STYLE_ARG = "system_lock_style_arg";
    static final String LOCK_PAGE_ORDER = "lock_page_order";
    static final String CHARACTER_ART = "character_art";
    static final String AUTO_BRIGHTNESS_DIM = "auto_brightness_dim";
    static final String MUTE_VOLUME_DIM = "mute_volume_dim";
    static final String LARGE_TILE_GLOW = "large_tile_glow";
    static final String TILE_LIQUID_GLASS = "tile_liquid_glass";
    static final String SLIDER_LIQUID_EFFECT = "slider_liquid_effect";
    static final String TILE_BLUR_STYLE = "tile_blur_style";
    static final String PHONE_ART = "phone_art";
    static final String CHIBI_WALLPAPER_ENABLED = "chibi_wallpaper_enabled";
    static final String CHIBI_WALLPAPER_FOLLOW = "chibi_wallpaper_follow";
    static final String GLOBAL_ADAPTATION = "global_adaptation";
    static final String DISABLE_FLAG_SECURE = "disable_flag_secure";
    static final String DISABLE_SCREEN_RECORD_PROTECT = "disable_screen_record_protect";
    static final String LOCK_THEME_CHARGING = "lock_theme_charging";
    static final String FINGERPRINT_THEME = "fingerprint_theme";
    static final String FINGERPRINT_THEME_STYLE = "fingerprint_theme_style";
    static final String FINGERPRINT_ACCENT_FOLLOW = "fingerprint_accent_follow";
    static final String OTA_CARD = "ota_card";
    static final String BROWSER_HIDE_SEARCH_CARD = "browser_hide_search_card";
    static final String CARD_CLOCK_THEME_GRADIENT = "card_clock_theme_gradient";
    static final String ICON_STYLE = "icon_style";
    static final String THIRD_PARTY_ICON_RADIUS = "third_party_icon_radius";
    static final String THIRD_PARTY_ICON_CROP = "third_party_icon_crop";
    static final String THIRD_PARTY_ICON_SCALE = "third_party_icon_scale";
    static final String ICON_RULES = "icon_rules";
    static final String THIRD_PARTY_ICON_REMOVE_BG = "third_party_icon_remove_bg";
    static final String THIRD_PARTY_ICON_TINT = "third_party_icon_tint";
    static final String THIRD_PARTY_ICON_GLOSS_STRENGTH = "third_party_icon_gloss_strength";
    static final String THIRD_PARTY_ICON_GRADIENT_STRENGTH = "third_party_icon_gradient_strength";
    static final String THIRD_PARTY_ICON_GRADIENT_HUE = "third_party_icon_gradient_hue";

    static final String WALLPAPER_EFFECT = "wallpaper_effect";
    static final String WALLPAPER_EFFECT_ENABLED = "wallpaper_effect_enabled";
    static final String PAGE_PRESET_WALLPAPER = "page_preset_wallpaper";
    static final String PAGE_CUSTOM_WALLPAPER_ID = "page_custom_wallpaper_id";
    static final String DESKTOP_BG_MODE = "desktop_bg_mode";
    static final String DESKTOP_BG_PRESET = "desktop_bg_preset";
    static final String DESKTOP_BG_CUSTOM_ID = "desktop_bg_custom_id";
    static final String LOCK_WALLPAPER = "lock_wallpaper";
    static final String RENDER_OPTIONS = "render_options";
    static final String SURFACE_OPTIONS = "surface_options";
    static final String MATERIAL_PARAMS = "material_params";
    static final String RESTART = "io.github.themeenhancer.action.RESTART_SCOPES";
    static final String RESTART_PHONE = "io.github.themeenhancer.action.RESTART_PHONE";
    static final String QUERY_PHONE = "io.github.themeenhancer.action.QUERY_PHONE";
    static final String RESTART_PACKAGES = "restart_packages";

    private static final int WALLPAPER_PAGE = 5;
    private static final int THEME_PAGE = 6;
    private static final int BACKGROUND_PARAMS_PAGE = 7;
    private static final int RUNTIME_LOGS_PAGE = 8;
    private static final int MATERIAL_PARAMS_PAGE = 9;
    private static final int SYSTEM_LOCK_STYLES_PAGE = 10;
    private static final int ICON_PAGE = 11;
    private static final int MATERIAL_GLASS_PAGE = 12;
    private static final int MATERIAL_SOLID_PAGE = 13;
    private static final int MATERIAL_GRADIENT_PAGE = 14;
    private static final int ICON_CUSTOM_STYLE_PAGE = 15;
    private static final int DEVICE_INFO_PAGE = 16;
    private static final int ABOUT_PAGE = 17;
    private static final String ABOUT_GITHUB_URL = "https://github.com/astella-ryo1/ThemeEnhancer";
    private static final String ABOUT_COOLAPK_URL = "https://www.coolapk.com/u/3292811";
    private static final int MATERIAL_PREVIEW_ALL = 0;
    private static final int MATERIAL_PREVIEW_GLASS = 1;
    private static final int MATERIAL_PREVIEW_SOLID = 2;
    private static final int MATERIAL_PREVIEW_GRADIENT = 3;
    private static final int REQUEST_SAVE_LOG = 1001;
    private static final int REQUEST_EXPORT_CONFIG = 1002;
    private static final int REQUEST_IMPORT_CONFIG = 1003;
    private static final int PAGE_SCOPES = ThemePreferences.ALL_MODIFICATION_SCOPES
            & ~(1 << LockWallpaper.scopeIndex("com.oplus.wallpapers"))
            & ~(1 << ThemePreferences.modificationScopeIndex("com.android.launcher"))
            & ~(1 << ThemePreferences.modificationScopeIndex("com.heytap.themestore"));
    private static final int CARD_SCOPES = PAGE_SCOPES
            & ~((1 << LockWallpaper.scopeIndex(SYSTEM_UI)) | (1 << LockWallpaper.scopeIndex("com.android.incallui")));
    private static final String[] PAGE_TITLES = {"ColorTE", "功能", "更多", "通知与控制中心", "锁屏",
            "壁纸", "系统界面", "背景参数调整", "运行日志", "材质参数", "选择使用的锁屏主题样式", "图标",
            "玻璃 / 液态玻璃", "纯色参数", "主题色渐变参数", "自定义图标样式", "设备信息", "关于模块"};
    private static final Style[] NOTIFICATION_STYLES = new Style[]{
            Style.OFF, Style.GLASS, Style.COLOR, Style.FLAT_GLASS, Style.LIQUID_GLASS};
    private static final int[] VOLUME_STYLE_VALUES = {
            ThemePreferences.VOLUME_STYLE_DEFAULT,
            ThemePreferences.VOLUME_STYLE_GRADIENT,
            ThemePreferences.VOLUME_STYLE_COLOR,
            ThemePreferences.VOLUME_STYLE_FLAT_GLASS,
            ThemePreferences.VOLUME_STYLE_FLAT_LIQUID_GLASS,
            ThemePreferences.VOLUME_STYLE_GLASS,
            ThemePreferences.VOLUME_STYLE_LIQUID_GLASS};
    private static final String[] VOLUME_STYLE_CHOICES = {"保持原样", "主题色渐变", "纯色", "玻璃", "玻璃(液体)", "液态玻璃", "液态玻璃(液体)"};
    private static final int[] POWER_SLIDER_VALUES = {
            ThemePreferences.POWER_SLIDER_DEFAULT,
            ThemePreferences.POWER_SLIDER_COLOR,
            ThemePreferences.POWER_SLIDER_FLAT_GLASS,
            ThemePreferences.POWER_SLIDER_GLASS};
    private static final String[] POWER_SLIDER_CHOICES = {"保持原样", "纯色", "玻璃", "液态玻璃"};
    private static final int[] FLUID_CLOUD_STYLE_VALUES = {
            ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT,
            ThemePreferences.FLUID_CLOUD_STYLE_SYSTEM,
            ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS,
            ThemePreferences.FLUID_CLOUD_STYLE_LIQUID_GLASS
    };
    private static final String[] FLUID_CLOUD_STYLE_CHOICES = {"保持原样", "系统默认", "玻璃", "液态玻璃"};
    private static final String[] ICON_STYLE_CHOICES = {"保持原样", "主题色渐变", "玻璃"};
    private static final int[] THIRD_PARTY_RADIUS_VALUES = {0, 7, 13, 19, 25};
    private static final String[] THIRD_PARTY_RADIUS_CHOICES = {"默认 (54%)", "60%", "65%", "70%", "75%"};
    private static final float[] THIRD_PARTY_CROP_VALUES = {1.0f, 0.95f, 0.9f, 0.85f, 0.8f, 0.75f, 0.7f, 0.6f, 0.5f};
    private static final String[] THIRD_PARTY_CROP_CHOICES = {
            "100% (默认)", "95%", "90%", "85%", "80%", "75%", "70%", "60%", "50%"};
    private static final float[] THIRD_PARTY_SCALE_VALUES = {1.3f, 1.2f, 1.1f, 1.0f, 0.9f, 0.8f, 0.7f, 0.6f, 0.5f};
    private static final String[] THIRD_PARTY_SCALE_CHOICES = {
            "1.3", "1.2", "1.1", "1.0 (默认)", "0.9", "0.8", "0.7", "0.6", "0.5"};
    private static final String[] WALLPAPER_EFFECT_CHOICES = {"保持原样", "关闭", "跟随锁屏主页", "蝴蝶飞舞", "星星闪烁"};
    private static final String[] LOCK_CHARGING_CHOICES = {"保持原样", "系统默认", "跟随锁屏主页壁纸", "Q 版充电动画"};
    private static final String[] FINGERPRINT_STYLE_CHOICES = {"保持原样", "系统默认", "跟随主题色"};
    private static final String[] CHIBI_WALLPAPER_CHOICES = {"保持原样", "关闭", "跟随锁屏主页"};
    private static final int[] QS_CORNER_VALUES = {0, 12, 16, 20, 24, 32};
    private static final String[] QS_CORNER_CHOICES = {"保持原样", "小圆角（12dp）", "中圆角（16dp）",
            "大圆角（20dp）", "圆润（24dp）", "胶囊 / 圆形（32dp）"};
    private static final int[] CARD_VALUES = {
            SurfaceOptions.DEFAULT,
            SurfaceOptions.COLOR,
            SurfaceOptions.FLAT_GLASS,
            SurfaceOptions.GLASS};
    private static final String[] CARD_CHOICES = {"保持原样", "纯色", "玻璃", "液态玻璃"};
    private static final String[] BACKGROUND_CHOICES = {"保持原样", "纯色", "跟随锁屏主页", "选择预设", "自定义"};
    private static final String[] PALETTE_CHOICES = {"保持原样", "锁屏主页取色", "自定义颜色"};
    private static final String PREF_UI_THEME_MODE = "ui_theme_mode";
    private static final String PREF_UI_THEME_COLOR = "ui_theme_color";
    private static final String PREF_UI_BG_MODE = "ui_bg_mode";
    private static final String PREF_THEME_PRESET = "theme_preset_mode";
    private static final String PREF_THEME_PRESET_BASE = "theme_preset_base";
    private static final String PREF_CUSTOM_MENU_ENABLED = "theme_preset_custom_menu";
    private static final int UI_THEME_DEFAULT = 0;
    private static final int UI_THEME_FOLLOW = 1;
    private static final int UI_THEME_CUSTOM = 2;
    private static final String[] UI_THEME_CHOICES = {"保持原样", "跟随主题设置", "自定义颜色"};
    private static final String[] UI_BG_CHOICES = {"保持原样", "纯色", "跟随桌面"};

    private final List<View> controls = new ArrayList<>();
    private final List<View> systemUiControls = new ArrayList<>();
    private final List<TabHolder> tabs = new ArrayList<>();
    private final List<View> screens = new ArrayList<>();
    private final List<TextView> sectionHeadings = new ArrayList<>();
    private final List<TextView> drawerCollapseButtons = new ArrayList<>();
    private final List<FrameLayout> monochromeBadges = new ArrayList<>();
    private final List<Switch> styledSwitches = new ArrayList<>();
    private final List<SeekBar> styledSliders = new ArrayList<>();
    private final List<ExpandableMultiSelect> drawers = new ArrayList<>();

    private SharedPreferences preferences;
    private SettingsUi ui;
    private FrameLayout rootContainer;
    private WallpaperBackdropView uiWallpaperLayer;
    private View uiScrimLayer;
    private LinearLayout toolbarHeader;
    private LinearLayout logsPageRoot;
    private LinearLayout systemLockStylesPageRoot;
    private int statusBarInset;
    private int navBarInset;
    private FrameLayout pages;
    private boolean drawingDockBackdrop;
    private TextView title;
    private ImageButton back;
    private LinearLayout navigation;
    private int screen;
    private int featureParent;

    private FrameLayout activationBadge;
    private TextView activation;
    private TextView activationTagline;
    private TextView framework;
    private TextView deviceEntryNote;
    private TextView deviceModel;
    private TextView deviceSystem;
    private TextView deviceBuild;
    private TextView deviceDisplayId;
    private TextView deviceBaseband;
    private TextView deviceKernel;
    private TextView deviceSecurityPatch;
    private TextView deviceHardware;
    private TextView aboutNameView;
    private TextView aboutVersionView;
    private TextView aboutAuthorView;

    private Switch moduleEnabled;
    private View moduleEnabledRow;
    private TextView moduleEnabledNote;
    private View unactivatedGuideDivider;
    private LinearLayout unactivatedGuideBox;
    private TextView unactivatedGuideText;
    private TextView unactivatedRestartButton;
    private TextView unactivatedReprobeButton;
    private final Handler reprobeHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingReprobeFirst;
    private Runnable pendingReprobeRetry;
    private TextView currentThemeNote;
    private ThemeLockButton themeLockButton;
    private View themeLockDivider;
    private boolean themeLocked;
    private int activeThemePreset = ThemePreset.NONE;
    private int baseThemePreset = ThemePreset.NONE;
    private boolean customMenuEnabled;
    private ValueAnimator featuresTabAnimator;
    private float featuresTabFraction;
    private TextView themePresetNote;
    private TextView themePresetBadge;
    private PresetStagePreviewView themePresetPreview;
    private ThemePresetPillView themePresetPill;
    private Switch themePresetCustomSwitch;
    private View themePresetCustomRow;
    private Integer pendingPresetTarget;
    private int pendingPresetRollback = ThemePreset.NONE;
    private String pendingPresetToast;
    private boolean pendingResetDefaults;
    private boolean customThemeActive;
    private Style selectedStyle = Style.GLASS;
    private SelectorHolder styleSelector;
    private SelectorHolder volumeStyleSelector;
    private SelectorHolder powerSliderSelector;
    private SelectorHolder qsCornerSelector;
    private View styleSpecificOptionsCard;
    private View qsThemeRow;
    private View qsCornerDivider;
    private View ongoingGradientRow;
    private View notificationDarkSolidRow;
    private View notificationDarkSolidDivider;
    private View characterArtRow;
    private View autoBrightnessDimRow;
    private View muteVolumeDimRow;
    private View largeTileGlowRow;
    private View tileLiquidGlassRow;
    private View sliderLiquidEffectRow;
    private View tileBlurStyleRow;
    private Switch qsTheme;
    private Switch ongoingGradient;
    private Switch notificationDarkSolid;
    private Switch darkTheme;
    private Switch bannerSync;
    private Switch characterArt;
    private Switch autoBrightnessDim;
    private Switch muteVolumeDim;
    private Switch largeTileGlow;
    private Switch tileLiquidGlass;
    private Switch sliderLiquidEffect;
    private Switch tileBlurStyle;
    private SelectorHolder fluidCloudStyleSelector;
    private SelectorHolder lockIslandStyleSelector;

    private record FeatureSearchItem(String title, String subtitle, String category, int pageIndex, View targetView) {}
    private final List<FeatureSearchItem> featureSearchIndex = new ArrayList<>();
    private static final String SEARCH_HISTORY = "feature_search_history";
    private LinearLayout searchHistoryArea;
    private LinearLayout featuresSearchCard;
    private ImageView featuresSearchIcon;
    private EditText featuresSearchInput;
    private TextView featuresSearchClear;
    private TextView featuresSearchCancel;
    private boolean featuresSearchActive;
    private ScrollView featuresScroll;
    private LinearLayout featuresCategoryCard;
    private LinearLayout featuresSearchResultsContainer;
    private final List<LinearLayout> cardGroups = new ArrayList<>();
    private LinearLayout styleCardGroup;
    private LinearLayout controlCenterOptionsCard;
    private LinearLayout notificationOptionsCard;
    private LinearLayout lockPagesCard;
    private LinearLayout wallpaperCard;
    private LinearLayout themeCard;
    private View backgroundParamsRow;
    private LinearLayout notificationsEmptyCard;
    private LinearLayout lockEmptyCard;
    private LinearLayout wallpaperEmptyCard;
    private LinearLayout themeEmptyCard;
    private LinearLayout iconEmptyCard;
    private LinearLayout iconGroup;
    private IconPreview iconPreview;
    private SelectorHolder customIconStyleSelector;
    private LinearLayout iconCustomStylePageRoot;
    private Switch customIconMasterSwitch;
    private EditText customIconSearchInput;
    private View customIconSearchClear;
    private static final String PREF_CUSTOM_ICON_CHECKS_COLLAPSED = "custom_icon_checks_collapsed";
    private LinearLayout customIconListCard;
    private TextView customIconHeaderTitle;
    private TextView customIconChecksToggle;
    private LinearLayout customIconHeaderChecks;
    private boolean customIconChecksCollapsed;
    private TextView customIconScanStatus;
    private TriStateCheckBox selectAllBgBox;
    private TriStateCheckBox selectAllGlossBox;
    private TriStateCheckBox selectAllGradientBox;
    private ListView customIconListView;
    private CustomIconStyleAdapter customIconAdapter;
    private final List<CustomIconAppEntry> customIconAllApps = new ArrayList<>();
    private final List<CustomIconAppEntry> customIconFilteredApps = new ArrayList<>();
    private volatile boolean customIconAppsLoaded;
    private volatile String customIconLoadedFingerprint = "";
    private String lastResumedIconPackFingerprint = "";
    private volatile boolean customIconAppsLoading;
    private volatile String customIconLoadingFingerprint = "";
    private int customIconLoadGen;
    private final Handler customIconSaveHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingCustomIconSave;
    private boolean customIconDirty;
    private int customGlobalTint;
    private final android.util.LruCache<String, Bitmap> rowIcons = new android.util.LruCache<>(32);
    private LinearLayout bgParamsEmptyCard;
    private LinearLayout matParamsEmptyCard;
    private TextView bgPreviewSectionHeading;
    private LinearLayout bgPreviewCard;
    private TextView bgParamsSectionHeading;
    private LinearLayout bgDrawerCard;
    private View bgGeneralDrawerWrapper;
    private View bgShadeDrawerWrapper;
    private TextView bgGeneralDrawerNote;
    private View bgGeneralPreviewBox;
    private View bgShadePreviewBox;
    private TextView bgPreviewNote;
    private TextView bgBackdropBlurHint;
    private LinearLayout matPreviewCard;
    private LinearLayout matDrawerCard;
    private View matGlassDrawerWrapper;
    private View matSolidDrawerWrapper;
    private View matGradientDrawerWrapper;
    private View lockLogoRow;
    private View lockPhoneRow;
    private TextView lockArtworkOwnerHint;
    private Switch lockSignature;
    private Switch lockShortcuts;
    private SelectorHolder shortcutsSelector;
    private SelectorHolder lockChargingSelector;
    private SelectorHolder fingerprintStyleSelector;
    private Switch lockPageBgSync;
    private Switch lockCardShift;
    private SelectorHolder lockBlankTapSelector;
    private Switch lockHighRefreshRate;
    private Switch lockCyclicSwipe;
    private Switch lockCustomPage;
    private View lockCustomPageRow;
    private Switch lockPanoramicAod;
    private View lockPanoramicAodRow;
    private Switch lockEntryAnimation;
    private Switch lockWidgetStyleFollow;
    private ContentObserver systemAodObserver;
    private View systemLockStylesRow;
    private View lockPageManagerRow;
    private TextView lockPageManagerNote;

    private RenderOptions appearance;
    private SurfaceOptions surfaces;
    private Switch scopeCustomization;
    private Switch immersive;
    private View immersiveRow;
    private Switch phoneArt;
    private SelectorHolder chibiWallpaperSelector;
    private SelectorHolder wallpaperEffectSelector;
    private Switch globalAdaptation;
    private Switch disableFlagSecure;
    private View disableFlagSecureDivider;
    private Switch disableScreenRecordProtect;
    private View disableScreenRecordProtectDivider;
    private Switch otaCard;
    private Switch browserHideSearchCard;
    private Switch cardClockThemeGradient;
    private SelectorHolder iconStyleSelector;
    private View iconParamsContainer;
    private SeekBar thirdPartyIconRadiusSlider;
    private SeekBar thirdPartyIconCropSlider;
    private SeekBar thirdPartyIconScaleSlider;
    private SeekBar thirdPartyIconGlossSlider;
    private SeekBar thirdPartyIconGradientSlider;
    private SeekBar thirdPartyIconHueSlider;
    private final Runnable iconSliderPreviewTask = () -> {
        if (!isDestroyed() && iconPreview != null) {
            iconPreview.updateFromSliders();
        }
    };
    private SelectorHolder colorModeSelector;
    private SelectorHolder scopeColorsSelector;
    private SelectorHolder cardModeSelector;
    private SelectorHolder scopeCardsSelector;
    private SelectorHolder backgroundModeSelector;
    private SelectorHolder pagePresetSelector;
    private SelectorHolder pageCustomWallpaperSelector;
    private SelectorHolder desktopBgModeSelector;
    private SelectorHolder desktopBgPresetSelector;
    private SelectorHolder desktopBgCustomSelector;
    private SelectorHolder scopeBackgroundsSelector;
    private SelectorHolder scopeLandscapeSelector;
    private ExpandableMultiSelect scopeModDrawer;
    private ExpandableMultiSelect restartDrawer;
    private ExpandableMultiSelect activeDrawer;
    private TextView uiThemeValue;
    private TextView uiBgValue;
    private SeekBar layerBlurSlider;
    private SeekBar brightnessSlider;
    private SeekBar contrastSlider;
    private SeekBar saturationSlider;
    private SeekBar transparencySlider;
    private SeekBar backdropBlurSlider;
    private TextView generalDrawerValue;
    private TextView shadeDrawerValue;
    private View generalDrawerBody;
    private View shadeDrawerBody;
    private ImageView generalDrawerArrow;
    private ImageView shadeDrawerArrow;
    private MaterialParams materialParams = MaterialParams.STANDARD;
    private View materialPreviewCanvas;
    private View materialGlassPreviewCanvas;
    private View materialSolidPreviewCanvas;
    private View materialGradientPreviewCanvas;
    private SeekBar glassRefractionSlider;
    private SeekBar glassDispersionSlider;
    private SeekBar glassBlurSlider;
    private SeekBar glassSpecularSlider;
    private SeekBar glassTintSlider;
    private SeekBar glassGrainSlider;
    private Switch glassGyroSwitch;
    private SeekBar glassGyroSensitivitySlider;
    private Switch glassDiurnalSwitch;
    private boolean materialLightResumed;
    private SeekBar solidAlphaSlider;
    private SeekBar solidBrightnessSlider;
    private SeekBar solidSaturationSlider;
    private SeekBar solidBorderSlider;
    private SeekBar gradientOrnamentSlider;
    private SeekBar gradientGlowSlider;
    private SeekBar gradientContrastSlider;
    private SeekBar gradientSaturationSlider;
    private TextView glassDrawerValue;
    private TextView liquidGlassDrawerValue;
    private TextView solidDrawerValue;
    private TextView gradientDrawerValue;
    private View liquidGlassDrawerBody;
    private ImageView liquidGlassDrawerArrow;
    private TextView logStatusView;
    private TextView logContentView;
    private ScrollView logScrollView;
    private TextView refreshLogsButton;
    private TextView clearLogsButton;
    private TextView saveLogsButton;
    private TextView shareLogsButton;
    private String currentLogText = "";
    private boolean loadingLogs;
    private boolean sharingLogs;
    private String pendingConfigToast;
    private ConfigBackup.ConfigData pendingConfigData;
    private ImageView generalPreviewLayer;
    private View shadePreviewUnderlying;
    private ImageView shadePreviewLayer;
    private Bitmap previewWallpaper;
    private boolean previewWallpaperPhoneArt = true;
    private int previewWallpaperBgMode = -1;
    private int previewWallpaperPreset = -1;
    private String previewWallpaperCustomId = "";
    private boolean previewWallpaperImmersive;
    private int previewWallpaperContrastDim = 255;
    private int previewFilterBrightness = Integer.MIN_VALUE;
    private int previewFilterContrast = Integer.MIN_VALUE;
    private int previewFilterSaturation = Integer.MIN_VALUE;
    private int previewFilterDim = Integer.MIN_VALUE;
    private ColorMatrixColorFilter previewBackdropFilter;
    private Bitmap uiBgWallpaper;
    private int uiBgWallpaperDesktopMode = -1;
    private int uiBgWallpaperDesktopPreset = -1;
    private String uiBgWallpaperDesktopCustomId = "";
    private int uiBgWallpaperVariant = -1;
    private boolean uiBgWallpaperPhoneArt = true;
    private boolean uiBgWallpaperLandscape;
    private boolean uiBgWallpaperChibiEnabled = true;
    private boolean uiBgWallpaperChibiFollow;
    private int uiBgWallpaperPortraitVariant = -1;
    private int uiBgWallpaperTargetW;
    private int uiBgWallpaperTargetH;
    private LinearLayout systemLockStylesGrid;
    private TextView systemLockStylesStatus;
    private TextView systemLockApplyButton;
    private TextView systemLockEditButton;
    private final List<SystemLockStyleItem> systemLockStyleItems = new ArrayList<>();
    private final Map<Integer, SystemLockStyleCard> systemLockStyleCards = new HashMap<>();
    private int activeSystemLockStyleId = -1;
    private int selectedSystemLockStyleId = -1;
    private static final int REQUEST_WARM_STYLES = 1004;
    private static final int REQUEST_EDIT_LOCK_STYLE = 1005;
    private static final int REQUEST_OPEN_THEME_MANAGER = 1007;
    private StyleRequest warmingStyles;
    private StyleRequest currentStyleRequest;
    private int nextStyleThumb;
    private int queuedStyleId = -1;
    private boolean applyingSystemLockStyle;
    private static final int PICKER_MODE_LOCK_STYLE = 0;
    private static final int PICKER_MODE_PAGE_WALLPAPER = 1;
    private static final int PICKER_MODE_DESKTOP_WALLPAPER = 2;
    private int themePickerMode = PICKER_MODE_LOCK_STYLE;
    private int themePickerParent = 4;
    private boolean reloadStylesOnNextResume;
    private boolean warmupFailed;
    private boolean wallpaperReady;
    private boolean stylesResumed;

    private BroadcastReceiver lockArtworkPackages;
    private boolean standaloneArtwork;
    private String startShortcut;
    private String endShortcut;
    private boolean pictorialAvailable;
    private int modificationScopes;
    private boolean syncing;
    private boolean waiting;
    private static final String PREF_TEST_MODE = "test_mode_skip_stale_dialog";
    private static final String PREF_PHONE_INJECTION_CONFIRMED = "phone_injection_confirmed";
    private AlertDialog staleScopeDialog;
    private AlertDialog phoneFirstRebootDialog;
    private boolean pendingPhoneRebootGuide;
    private boolean staleScopeRequired;
    private boolean staleScopeRetriedFallback;
    private boolean adbInstalled;
    private Switch testModeSwitch;
    private TextView scopesSectionHeader;
    private LinearLayout scopesSectionCard;
    private AlertDialog invalidScopeDialog;
    private boolean scopeProbeReceived;
    private boolean moduleProbeActive;
    private int invalidScopeMask;
    private int lastAlertedInvalidMask;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("style_options", MODE_PRIVATE);
        adbInstalled = detectAdbInstall();
        customIconChecksCollapsed = preferences.getBoolean(PREF_CUSTOM_ICON_CHECKS_COLLAPSED, false);
        appearance = RenderOptions.read(this);
        surfaces = SurfaceOptions.read(this, appearance);
        materialParams = MaterialParams.refresh(this);
        GlassDynamicLight.setPaused(true);

        ui = new SettingsUi(this);
        applyUiThemeMode();

        LinearLayout home = ui.body();
        LinearLayout features = ui.body();
        LinearLayout module = ui.body();
        LinearLayout notifications = ui.body();
        LinearLayout lock = ui.body();
        LinearLayout wallpaper = ui.body();
        LinearLayout themePage = ui.body();
        LinearLayout iconPage = ui.body();
        LinearLayout paramsPage = ui.body();
        LinearLayout materialPage = ui.body();
        LinearLayout materialGlassPage = ui.body();
        LinearLayout materialSolidPage = ui.body();
        LinearLayout materialGradientPage = ui.body();
        LinearLayout deviceInfoPage = ui.body();
        LinearLayout aboutPage = ui.body();

        buildHomePage(home);
        buildDeviceInfoPage(deviceInfoPage);
        buildAboutPage(aboutPage);
        buildNotificationsPage(notifications);
        buildLockPage(lock);
        appearanceControls(wallpaper, themePage, iconPage, module);
        backgroundParamsControls(paramsPage);
        materialParamsControls(materialPage, materialGlassPage, materialSolidPage, materialGradientPage);

        rootContainer = new FrameLayout(this) {
            @Override public void onDescendantInvalidated(View child, View target) {
                super.onDescendantInvalidated(child, target);
                if (child == uiWallpaperLayer || child == uiScrimLayer) invalidateDock();
            }
        };
        rootContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> invalidateDock());
        rootContainer.setBackgroundColor(ui.background);
        uiWallpaperLayer = new WallpaperBackdropView(this);
        uiWallpaperLayer.setVisibility(View.GONE);
        rootContainer.addView(uiWallpaperLayer, new FrameLayout.LayoutParams(-1, -1));
        uiScrimLayer = new View(this);
        uiScrimLayer.setVisibility(View.GONE);
        rootContainer.addView(uiScrimLayer, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout root = ui.column();
        title = ui.text("", 24, ui.primary);
        back = new ImageButton(this);
        back.setImageResource(R.drawable.settings_icon_back);
        back.setImageTintList(ColorStateList.valueOf(ui.primary));
        back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        back.setPadding(dp(9), dp(9), dp(9), dp(9));
        back.setBackground(ui.shape(ui.surface, 20));
        back.setElevation(dp(3));
        back.setContentDescription("返回");
        back.setOnClickListener(v -> onBackPressed());
        toolbarHeader = ui.toolbar(title, back);
        root.addView(toolbarHeader);

        LinearLayout featuresRoot = buildFeaturesPage(features);

        FrameLayout pageHost = new FrameLayout(this) {
            @Override public void onDescendantInvalidated(View child, View target) {
                super.onDescendantInvalidated(child, target);
                if (child == pages) invalidateDock();
            }
        };
        root.addView(pageHost, new LinearLayout.LayoutParams(-1, 0, 1));
        pages = new FrameLayout(this);
        pageHost.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        pages.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> invalidateDock());
        for (LinearLayout page : List.of(home, features, module, notifications, lock, wallpaper, themePage, paramsPage)) {
            if (page == features) {
                screens.add(featuresRoot);
                pages.addView(featuresRoot, new FrameLayout.LayoutParams(-1, -1));
                continue;
            }
            ScrollView scroll = ui.scroll(page);
            screens.add(scroll);
            pages.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        }
        logsPageRoot = buildRuntimeLogsPage();
        screens.add(logsPageRoot);
        pages.addView(logsPageRoot, new FrameLayout.LayoutParams(-1, -1));
        ScrollView materialScroll = ui.scroll(materialPage);
        screens.add(materialScroll);
        pages.addView(materialScroll, new FrameLayout.LayoutParams(-1, -1));
        systemLockStylesPageRoot = buildSystemLockStylesPage();
        screens.add(systemLockStylesPageRoot);
        pages.addView(systemLockStylesPageRoot, new FrameLayout.LayoutParams(-1, -1));
        ScrollView iconScroll = ui.scroll(iconPage);
        screens.add(iconScroll);
        pages.addView(iconScroll, new FrameLayout.LayoutParams(-1, -1));
        for (LinearLayout subPage : List.of(materialGlassPage, materialSolidPage, materialGradientPage)) {
            ScrollView subScroll = ui.scroll(subPage);
            screens.add(subScroll);
            pages.addView(subScroll, new FrameLayout.LayoutParams(-1, -1));
        }
        iconCustomStylePageRoot = buildIconCustomStylePage();
        screens.add(iconCustomStylePageRoot);
        pages.addView(iconCustomStylePageRoot, new FrameLayout.LayoutParams(-1, -1));
        ScrollView deviceInfoScroll = ui.scroll(deviceInfoPage);
        screens.add(deviceInfoScroll);
        pages.addView(deviceInfoScroll, new FrameLayout.LayoutParams(-1, -1));
        ScrollView aboutScroll = ui.scroll(aboutPage);
        screens.add(aboutScroll);
        pages.addView(aboutScroll, new FrameLayout.LayoutParams(-1, -1));
        buildFeatureSearchIndex();

        buildNavigationDock(pageHost);
        View.OnScrollChangeListener refreshDock = (v, x, y, oldX, oldY) -> invalidateDock();
        featuresScroll.setOnScrollChangeListener(refreshDock);
        for (View page : screens) {
            if (page instanceof ScrollView scroll) scroll.setOnScrollChangeListener(refreshDock);
        }
        rootContainer.addView(root, new FrameLayout.LayoutParams(-1, -1));
        ui.enableEdgeToEdge();
        rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets topInsets = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            Insets navInsets = insets.getInsets(WindowInsets.Type.navigationBars());
            statusBarInset = topInsets.top;
            navBarInset = navInsets.bottom;
            applyEdgeToEdgeInsets();
            return insets;
        });
        setContentView(rootContainer);
        rootContainer.requestApplyInsets();
        ui.styleEdgeToEdgeBars(!ui.dark, !ui.dark);
        RuntimeLogStore.logApp(this, "Control", "ControlActivity opened (" + appVersion() + ")");

        customThemeActive = ThemePreferences.isCustomThemeApplied();
        registerSystemAodObserver();
        applyThemeColors();
        updateAppearance();
        updateModule(ThemePreferences.readModule(this));
        initThemePresetState();
        if (savedInstanceState != null) {
            featureParent = savedInstanceState.getInt("feature_parent");
            themePickerMode = savedInstanceState.getInt("theme_picker_mode", PICKER_MODE_LOCK_STYLE);
            themePickerParent = savedInstanceState.getInt("theme_picker_parent", 4);
            selectedSystemLockStyleId = savedInstanceState.getInt("theme_picker_selection", -1);
            int restoredScreen = savedInstanceState.getInt("screen");
            navigate(restoredScreen);
            if (restoredScreen == SYSTEM_LOCK_STYLES_PAGE) {
                loadSystemLockStyles();
            }
        } else {
            navigate(0);
        }
    }

    private void buildHomePage(LinearLayout home) {
        LinearLayout overview = ui.group(home);
        LinearLayout statusRow = paddedRow(14);
        activationBadge = ui.iconBadge(R.drawable.settings_icon_activated, ui.selection, ui.accent, 40, 22, 12);
        LinearLayout.LayoutParams badgeLp = (LinearLayout.LayoutParams) activationBadge.getLayoutParams();
        badgeLp.setMarginEnd(dp(12));
        statusRow.addView(activationBadge);
        LinearLayout statusText = ui.column();
        activation = ui.text("正在检测模块", 17, ui.primary);
        activation.setTypeface(null, Typeface.BOLD);
        statusText.addView(activation);
        activationTagline = secondaryNote("正在检测作用域…");
        activationTagline.setSingleLine(true);
        statusText.addView(activationTagline, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        statusRow.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1f));
        overview.addView(statusRow);

        overview.addView(ui.divider(56));
        LinearLayout versionFrameworkRow = paddedRow(11);
        LinearLayout versionCell = ui.horizontal();
        versionCell.addView(monochromeBadge(R.drawable.settings_icon_info));
        LinearLayout versionTexts = ui.column();
        versionTexts.addView(ui.text("模块版本", 14.5f, ui.primary));
        TextView versionDetail = ui.text(appVersion(), 11f, ui.secondary);
        versionDetail.setPadding(0, dp(2), 0, 0);
        versionDetail.setSingleLine(true);
        versionDetail.setEllipsize(TextUtils.TruncateAt.END);
        versionTexts.addView(versionDetail);
        versionCell.addView(versionTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        versionFrameworkRow.addView(versionCell, new LinearLayout.LayoutParams(0, -2, 1.06f));

        View verticalDivider = new View(this);
        verticalDivider.setBackgroundColor(ui.divider);
        LinearLayout.LayoutParams verticalDividerLp = new LinearLayout.LayoutParams(
                Math.max(1, Math.round(ui.dpF(0.75f))), dp(32));
        verticalDividerLp.setMarginStart(dp(4));
        verticalDividerLp.setMarginEnd(dp(4));
        versionFrameworkRow.addView(verticalDivider, verticalDividerLp);

        LinearLayout frameworkCell = ui.horizontal();
        frameworkCell.addView(monochromeBadge(R.drawable.settings_icon_framework));
        LinearLayout frameworkTexts = ui.column();
        frameworkTexts.addView(ui.text("框架状态", 14.5f, ui.primary));
        framework = ui.text("等待响应", 11f, ui.secondary);
        framework.setPadding(0, dp(2), 0, 0);
        framework.setSingleLine(true);
        framework.setEllipsize(TextUtils.TruncateAt.END);
        frameworkTexts.addView(framework);
        frameworkCell.addView(frameworkTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        versionFrameworkRow.addView(frameworkCell, new LinearLayout.LayoutParams(0, -2, 0.94f));
        overview.addView(versionFrameworkRow);

        overview.addView(ui.divider(56));
        moduleEnabled = iconSwitchRow(overview, R.drawable.settings_icon_power, "启用模块修改",
                "正在检测当前主题…",
                enabled -> sendControl(controlIntent().putExtra(MODULE_ENABLED, enabled), "正在切换模块修改…"));
        moduleEnabledRow = (View) moduleEnabled.getTag();
        moduleEnabledNote = moduleEnabledRow != null ? moduleEnabledRow.findViewWithTag("row_note") : null;
        if (moduleEnabledNote != null) {
            moduleEnabledNote.setMaxLines(2);
            moduleEnabledNote.setEllipsize(TextUtils.TruncateAt.END);
        }
        if (moduleEnabledRow != null) {
            moduleEnabledRow.setOnClickListener(v -> {
                if (moduleEnabled.isEnabled()) {
                    moduleEnabled.performClick();
                    return;
                }
                if (waiting) {
                    return;
                }
                String hint = ThemePreferences.disabledModuleSwitchHint(
                        scopeProbeReceived, moduleProbeActive, customThemeActive);
                if (hint != null) {
                    Toast.makeText(ControlActivity.this, hint, Toast.LENGTH_LONG).show();
                }
            });
        }

        unactivatedGuideDivider = ui.divider(16);
        unactivatedGuideDivider.setVisibility(View.GONE);
        overview.addView(unactivatedGuideDivider);
        unactivatedGuideBox = ui.column();
        unactivatedGuideBox.setPadding(dp(10), dp(10), dp(10), dp(12));
        unactivatedGuideBox.setVisibility(View.GONE);
        unactivatedGuideText = ui.text(ThemePreferences.unactivatedGuideMessage(), 12.5f, ui.secondary);
        unactivatedGuideText.setLineSpacing(dp(2), 1f);
        unactivatedGuideBox.addView(unactivatedGuideText, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout guideButtons = ui.horizontal();
        LinearLayout.LayoutParams guideButtonsLp = new LinearLayout.LayoutParams(-1, -2);
        guideButtonsLp.topMargin = dp(10);
        unactivatedRestartButton = ui.text("重启系统界面", 14f, Color.WHITE);
        unactivatedRestartButton.setTypeface(null, Typeface.BOLD);
        unactivatedRestartButton.setGravity(Gravity.CENTER);
        unactivatedRestartButton.setMinimumHeight(dp(40));
        unactivatedRestartButton.setPadding(dp(14), dp(9), dp(14), dp(9));
        unactivatedRestartButton.setSingleLine(true);
        unactivatedRestartButton.setBackground(ui.shape(ui.accent, 12));
        unactivatedRestartButton.setOnClickListener(v -> restartScopesViaRoot(List.of(SYSTEM_UI), false));
        LinearLayout.LayoutParams restartBtnLp = new LinearLayout.LayoutParams(0, -2, 1f);
        restartBtnLp.setMarginEnd(dp(8));
        guideButtons.addView(unactivatedRestartButton, restartBtnLp);

        unactivatedReprobeButton = ui.text("重新检测", 14f, ui.accent);
        unactivatedReprobeButton.setTypeface(null, Typeface.BOLD);
        unactivatedReprobeButton.setGravity(Gravity.CENTER);
        unactivatedReprobeButton.setMinimumHeight(dp(40));
        unactivatedReprobeButton.setPadding(dp(16), dp(9), dp(16), dp(9));
        unactivatedReprobeButton.setSingleLine(true);
        unactivatedReprobeButton.setBackground(ui.shape(ui.selection, 12));
        unactivatedReprobeButton.setOnClickListener(v -> {
            if (!waiting) {
                sendControl(controlIntent().putExtra(SHORTCUT_QUERY, true), "正在重新检测模块状态…");
                probePhoneInjection();
            }
        });
        guideButtons.addView(unactivatedReprobeButton, new LinearLayout.LayoutParams(-2, -2));
        unactivatedGuideBox.addView(guideButtons, guideButtonsLp);
        overview.addView(unactivatedGuideBox);

        LinearLayout themePresetCard = ui.group(home);
        LinearLayout presetContent = ui.column();
        presetContent.setPadding(dp(6), dp(12), dp(6), dp(10));

        LinearLayout presetHeader = ui.horizontal();
        presetHeader.addView(monochromeBadge(R.drawable.settings_icon_controls));
        LinearLayout presetTexts = ui.column();
        TextView presetTitle = ui.text("主题预设", 16f, ui.primary);
        presetTitle.setTypeface(null, Typeface.BOLD);
        presetTexts.addView(presetTitle);
        themePresetNote = secondaryNote(themePresetNoteText(activeThemePreset));
        themePresetNote.setSingleLine(true);
        presetTexts.addView(themePresetNote);
        presetHeader.addView(presetTexts, new LinearLayout.LayoutParams(0, -2, 1f));

        themePresetBadge = ui.text("", 12.5f, ui.accent);
        themePresetBadge.setTypeface(null, Typeface.BOLD);
        themePresetBadge.setPadding(dp(11), dp(4), dp(11), dp(4));
        themePresetBadge.setSingleLine(true);
        LinearLayout.LayoutParams badgePillLp = new LinearLayout.LayoutParams(-2, -2);
        badgePillLp.setMarginStart(dp(8));
        presetHeader.addView(themePresetBadge, badgePillLp);
        presetContent.addView(presetHeader);

        themePresetPreview = new PresetStagePreviewView();
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(-1, -2);
        previewLp.topMargin = dp(10);
        presetContent.addView(themePresetPreview, previewLp);

        themePresetPill = new ThemePresetPillView(this::onThemePresetSelected, this::onThemePresetPreviewHover);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(-1, dp(50));
        pillLp.topMargin = dp(10);
        presetContent.addView(themePresetPill, pillLp);
        themePresetCard.addView(presetContent);

        themePresetCustomSwitch = switchRow(themePresetCard, "启用功能菜单",
                "展开底部「功能」菜单自由微调", true, this::onCustomPresetSwitchChanged);
        themePresetCustomRow = (View) themePresetCustomSwitch.getTag();
        updateThemePresetBadge(activeThemePreset);

        themePresetCard.addView(ui.divider(4));
        LinearLayout themeLockRow = ui.horizontal();
        themeLockRow.setPadding(0, dp(2), dp(4), dp(2));
        themeLockRow.setMinimumHeight(dp(52));

        LinearLayout themeEntryArea = ui.horizontal();
        themeEntryArea.setBackground(ui.ripple(12));
        themeEntryArea.setPadding(dp(6), dp(9), dp(6), dp(9));
        LinearLayout themeTexts = ui.column();
        themeTexts.addView(ui.text("主题管理页面", 16, ui.primary));
        currentThemeNote = secondaryNote("正在检测当前主题…");
        currentThemeNote.setMaxLines(2);
        currentThemeNote.setEllipsize(TextUtils.TruncateAt.END);
        themeTexts.addView(currentThemeNote);
        themeEntryArea.addView(themeTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView themeArrow = rightIcon(R.drawable.settings_icon_chevron_right, 18);
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        arrowLp.setMarginStart(dp(6));
        themeEntryArea.addView(themeArrow, arrowLp);
        themeEntryArea.setOnClickListener(v -> openSystemThemeManager());
        themeLockRow.addView(themeEntryArea, new LinearLayout.LayoutParams(0, -2, 1f));

        themeLockDivider = new View(this);
        themeLockDivider.setBackgroundColor(ui.divider);
        LinearLayout.LayoutParams themeDivLp = new LinearLayout.LayoutParams(
                Math.max(1, Math.round(ui.dpF(0.75f))), dp(28));
        themeDivLp.setMarginStart(dp(6));
        themeDivLp.setMarginEnd(dp(6));
        themeLockRow.addView(themeLockDivider, themeDivLp);

        themeLockButton = new ThemeLockButton(this);
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        themeLockRow.addView(themeLockButton, lockLp);
        View.OnClickListener toggleThemeLock = v -> {
            if (waiting) {
                return;
            }
            if (!moduleProbeActive) {
                if (scopeProbeReceived) {
                    Toast.makeText(this, "请先在 LSPosed 启用模块并重启系统界面或手机", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            boolean next = !themeLocked;
            themeLocked = next;
            updateThemeLockUi(true);
            sendControl(controlIntent().putExtra(LOCK_SYSTEM_APPLY_GUARD, next),
                    next ? "正在锁定当前主题…" : "正在解锁当前主题…");
        };
        themeLockButton.setOnClickListener(toggleThemeLock);
        themePresetCard.addView(themeLockRow);

        LinearLayout homeQuickGroup = ui.group(home);
        LinearLayout deviceEntryRow = paddedRow(12);
        deviceEntryRow.setBackground(ui.ripple(14));
        deviceEntryRow.addView(monochromeBadge(R.drawable.settings_icon_device));
        LinearLayout deviceEntryTexts = ui.column();
        deviceEntryTexts.addView(ui.text("设备信息", 16, ui.primary));
        deviceEntryNote = secondaryNote(formatDeviceEntryNote(
                android.os.Build.MODEL + " · Android " + android.os.Build.VERSION.RELEASE));
        deviceEntryNote.setSingleLine(true);
        deviceEntryTexts.addView(deviceEntryNote);
        deviceEntryRow.addView(deviceEntryTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        deviceEntryRow.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        deviceEntryRow.setOnClickListener(v -> navigate(DEVICE_INFO_PAGE));
        homeQuickGroup.addView(deviceEntryRow);
    }

    private void buildDeviceInfoPage(LinearLayout devicePage) {
        LinearLayout device = ui.group(devicePage);
        deviceModel = infoIconRow(device, R.drawable.settings_icon_device, "设备型号", android.os.Build.MODEL);
        device.addView(ui.divider(56));
        deviceSystem = infoIconRow(device, R.drawable.settings_icon_system, "系统版本",
                "Android " + android.os.Build.VERSION.RELEASE);
        device.addView(ui.divider(56));
        deviceBuild = infoIconRow(device, R.drawable.settings_icon_build, "版本号（OTA）", android.os.Build.DISPLAY);
        device.addView(ui.divider(56));
        deviceDisplayId = infoIconRow(device, R.drawable.settings_icon_info, "显示版本号", android.os.Build.DISPLAY);
        device.addView(ui.divider(56));
        deviceBaseband = infoIconRow(device, R.drawable.settings_icon_framework, "基带版本", "正在读取…");
        device.addView(ui.divider(56));
        deviceKernel = infoIconRow(device, R.drawable.settings_icon_logs, "内核版本", "正在读取…");
        device.addView(ui.divider(56));
        deviceSecurityPatch = infoIconRow(device, R.drawable.settings_icon_activated, "Android 安全补丁",
                android.os.Build.VERSION.SECURITY_PATCH);
        device.addView(ui.divider(56));
        deviceHardware = infoIconRow(device, R.drawable.settings_icon_controls, "硬件平台", android.os.Build.HARDWARE);
        readDevice();
    }

    private void buildAboutPage(LinearLayout aboutPage) {
        LinearLayout hero = ui.column();
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(16), dp(40), dp(16), dp(36));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setContentDescription("ColorTE 图标");
        hero.addView(icon, new LinearLayout.LayoutParams(dp(96), dp(96)));

        aboutNameView = ui.text("ColorTE", 27, ui.primary);
        aboutNameView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        aboutNameView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-2, -2);
        nameLp.topMargin = dp(20);
        hero.addView(aboutNameView, nameLp);

        aboutVersionView = ui.text(aboutVersionText(), 14.5f, ui.secondary);
        aboutVersionView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(-2, -2);
        versionLp.topMargin = dp(8);
        hero.addView(aboutVersionView, versionLp);

        aboutAuthorView = ui.text("作者: Astella", 14.5f, ui.secondary);
        aboutAuthorView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams authorLp = new LinearLayout.LayoutParams(-2, -2);
        authorLp.topMargin = dp(4);
        hero.addView(aboutAuthorView, authorLp);

        aboutPage.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout linksCard = ui.group(aboutPage);
        linksCard.setPadding(dp(14), dp(6), dp(14), dp(6));
        addAboutLinkRow(linksCard, "在 GitHub 查看源码", ABOUT_GITHUB_URL);
        addAboutLinkRow(linksCard, "访问作者的酷安主页", ABOUT_COOLAPK_URL);
    }

    private void addAboutLinkRow(LinearLayout card, String label, String url) {
        LinearLayout row = ui.horizontal();
        row.setPadding(dp(8), dp(16), dp(6), dp(16));
        row.setMinimumHeight(dp(56));
        row.setBackground(ui.ripple(14));
        row.addView(ui.text(label, 16, ui.primary), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        row.setOnClickListener(v -> openExternalUrl(url));
        card.addView(row);
    }

    private void openExternalUrl(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "未找到可打开链接的应用", Toast.LENGTH_SHORT).show();
        }
    }

    private void updateAboutHeroColors(int primaryColor, int secondaryColor) {
        if (aboutNameView != null) {
            aboutNameView.setTextColor(primaryColor);
        }
        if (aboutVersionView != null) {
            aboutVersionView.setTextColor(secondaryColor);
        }
        if (aboutAuthorView != null) {
            aboutAuthorView.setTextColor(secondaryColor);
        }
    }

    private LinearLayout buildFeaturesPage(LinearLayout features) {
        LinearLayout featuresRoot = ui.column();

        LinearLayout searchHeader = ui.horizontal();
        searchHeader.setGravity(Gravity.CENTER_VERTICAL);
        searchHeader.setPadding(dp(16), dp(4), dp(16), dp(8));
        searchHeader.setFocusable(true);
        searchHeader.setFocusableInTouchMode(true);

        featuresSearchCard = ui.horizontal();
        featuresSearchCard.setGravity(Gravity.CENTER_VERTICAL);
        featuresSearchCard.setPadding(dp(14), dp(4), dp(10), dp(4));
        searchHeader.addView(featuresSearchCard, new LinearLayout.LayoutParams(0, dp(46), 1f));

        featuresSearchCancel = ui.text("取消", 15, ui.accent);
        featuresSearchCancel.setGravity(Gravity.CENTER);
        featuresSearchCancel.setPadding(dp(12), dp(8), dp(2), dp(8));
        featuresSearchCancel.setVisibility(View.GONE);
        featuresSearchCancel.setOnClickListener(v -> exitFeaturesSearch());
        searchHeader.addView(featuresSearchCancel, new LinearLayout.LayoutParams(-2, -2));

        featuresRoot.addView(searchHeader, new LinearLayout.LayoutParams(-1, -2));

        featuresSearchIcon = new ImageView(this);
        featuresSearchIcon.setImageResource(android.R.drawable.ic_menu_search);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconLp.setMarginEnd(dp(10));
        featuresSearchCard.addView(featuresSearchIcon, iconLp);

        featuresSearchInput = new EditText(this);
        featuresSearchInput.setHint("搜索功能…");
        featuresSearchInput.setSingleLine(true);
        featuresSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        featuresSearchInput.setTextSize(15f);
        featuresSearchInput.setBackground(null);
        featuresSearchInput.setPadding(0, dp(6), 0, dp(6));
        featuresSearchInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                enterFeaturesSearch();
            }
        });
        featuresSearchInput.setOnClickListener(v -> enterFeaturesSearch());
        featuresSearchCard.setOnClickListener(v -> {
            enterFeaturesSearch();
            featuresSearchInput.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) {
                imm.showSoftInput(featuresSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        });
        featuresSearchCard.addView(featuresSearchInput, new LinearLayout.LayoutParams(0, -2, 1f));

        featuresSearchClear = ui.text("×", 20, ui.secondary);
        featuresSearchClear.setGravity(Gravity.CENTER);
        featuresSearchClear.setPadding(dp(8), dp(2), dp(8), dp(2));
        featuresSearchClear.setVisibility(View.GONE);
        featuresSearchClear.setOnClickListener(v -> featuresSearchInput.setText(""));
        featuresSearchCard.addView(featuresSearchClear);

        featuresSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String query = s == null ? "" : s.toString();
                featuresSearchClear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                filterFeaturesSearch(query);
            }
        });

        featuresSearchInput.setOnEditorActionListener((input, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            rememberSearch();
            InputMethodManager keyboard = getSystemService(InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
            return true;
        });
        searchHistoryArea = ui.column();
        features.addView(searchHistoryArea, new LinearLayout.LayoutParams(-1, -2));
        refreshSearchHistory();

        LinearLayout card = ui.group(features);
        featuresCategoryCard = card;
        addFeatureEntry(card, 3, R.drawable.settings_icon_notification, 0xff3b82f6,
                "通知卡片、音量电源、控制中心与流体云", false);
        addFeatureEntry(card, 4, R.drawable.settings_icon_lock, 0xff06b6d4,
                "锁屏样式、Logo、图案、签名与快捷入口", true);
        addFeatureEntry(card, WALLPAPER_PAGE, R.drawable.settings_icon_wallpaper, 0xff9333ea,
                "页面与桌面背景、背景参数、Q 版与动态特效", true);
        addFeatureEntry(card, THEME_PAGE, R.drawable.settings_icon_system_ui, 0xffec4899,
                "卡片样式、主题色、OTA 卡片与页面组件", true);
        addFeatureEntry(card, ICON_PAGE, R.drawable.settings_icon_icon_pack, 0xfff59e0b,
                "全局图标样式、第三方图标比例与缩放", true);
        addFeatureEntry(card, MATERIAL_PARAMS_PAGE, R.drawable.settings_icon_controls, 0xff6366f1,
                "调节液态玻璃、纯色与主题色渐变材质参数", true);

        featuresSearchResultsContainer = ui.column();
        featuresSearchResultsContainer.setVisibility(View.GONE);
        features.addView(featuresSearchResultsContainer, new LinearLayout.LayoutParams(-1, -2));

        featuresScroll = ui.scroll(features);
        featuresRoot.addView(featuresScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return featuresRoot;
    }

    private void buildFeatureSearchIndex() {
        featureSearchIndex.clear();
        int[] searchablePages = {3, 4, WALLPAPER_PAGE, THEME_PAGE, ICON_PAGE, BACKGROUND_PARAMS_PAGE,
                MATERIAL_PARAMS_PAGE, MATERIAL_GLASS_PAGE, MATERIAL_SOLID_PAGE, MATERIAL_GRADIENT_PAGE, 2};
        for (int pageIndex : searchablePages) {
            if (pageIndex < 0 || pageIndex >= screens.size()) {
                continue;
            }
            View root = screens.get(pageIndex);
            View content = root instanceof ScrollView sv && sv.getChildCount() > 0 ? sv.getChildAt(0) : root;
            if (!(content instanceof ViewGroup container)) {
                continue;
            }
            String category = PAGE_TITLES[pageIndex];
            for (int i = 0; i < container.getChildCount(); i++) {
                View child = container.getChildAt(i);
                if (child == iconPreview) continue;
                if (!(child instanceof LinearLayout group) || group.getChildCount() == 0) {
                    continue;
                }
                for (int j = 0; j < group.getChildCount(); j++) {
                    View item = group.getChildAt(j);
                    if (item.getLayoutParams() != null && item.getLayoutParams().height > 0
                            && item.getLayoutParams().height <= dp(2)) {
                        continue;
                    }
                    String[] texts = extractRowTitleAndSubtitle(item);
                    if (!texts[0].isEmpty()) {
                        featureSearchIndex.add(new FeatureSearchItem(texts[0], texts[1], category, pageIndex, item));
                    }
                }
            }
        }
    }

    private static String[] extractRowTitleAndSubtitle(View root) {
        List<String> found = new ArrayList<>(2);
        collectRowTexts(root, found);
        String titleText = found.isEmpty() ? "" : found.get(0);
        String subText = found.size() > 1 ? found.get(1) : "";
        return new String[]{titleText, subText};
    }

    private static void collectRowTexts(View view, List<String> out) {
        if (out.size() >= 2 || view == null) {
            return;
        }
        if (view instanceof TextView tv && !(view instanceof Switch) && !(view instanceof CheckBox)) {
            if ((tv.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK) != Gravity.END) {
                CharSequence cs = tv.getText();
                if (cs != null) {
                    String s = cs.toString().trim();
                    if (!s.isEmpty() && !s.equals("×")) {
                        out.add(s);
                    }
                }
            }
            return;
        }
        if (view instanceof ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectRowTexts(vg.getChildAt(i), out);
                if (out.size() >= 2) {
                    return;
                }
            }
        }
    }

    private int currentCardSurfaceColor() {
        int mode = readUiBgMode();
        if (mode == SurfaceOptions.COLOR) {
            return ui.dark ? 0xe0212331 : 0xecffffff;
        }
        if (mode == SurfaceOptions.LOCK) {
            return ui.dark ? 0xd4212331 : 0xe0ffffff;
        }
        return ui.surface;
    }

    private LinearLayout createTransientCard(LinearLayout parent) {
        LinearLayout card = ui.column();
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
            }
        });
        card.setBackground(ui.shape(currentCardSurfaceColor(), 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        parent.addView(card, lp);
        return card;
    }

    private List<String> searchHistory() {
        List<String> words = new ArrayList<>();
        try {
            JSONArray data = new JSONArray(preferences.getString(SEARCH_HISTORY, "[]"));
            for (int i = 0; i < data.length() && words.size() < 8; i++) {
                if (data.opt(i) instanceof String value) {
                    String word = value.trim();
                    if (!word.isEmpty() && words.stream().noneMatch(word::equalsIgnoreCase)) words.add(word);
                }
            }
        } catch (JSONException | ClassCastException invalid) {
            preferences.edit().remove(SEARCH_HISTORY).apply();
        }
        return words;
    }

    private void rememberSearch() {
        String word = featuresSearchInput.getText().toString().trim();
        if (word.isEmpty()) return;
        List<String> words = searchHistory();
        words.removeIf(word::equalsIgnoreCase);
        words.add(0, word);
        if (words.size() > 8) words.remove(8);
        preferences.edit().putString(SEARCH_HISTORY, new JSONArray(words).toString()).apply();
    }

    private void enterFeaturesSearch() {
        if (featuresSearchActive) {
            return;
        }
        featuresSearchActive = true;
        if (featuresSearchCancel != null) {
            featuresSearchCancel.setVisibility(View.VISIBLE);
        }
        if (navigation != null && screen == 1) {
            navigation.setVisibility(View.GONE);
        }
        String q = featuresSearchInput == null || featuresSearchInput.getText() == null
                ? "" : featuresSearchInput.getText().toString();
        filterFeaturesSearch(q);
    }

    private void exitFeaturesSearch() {
        boolean wasActive = featuresSearchActive;
        featuresSearchActive = false;
        if (featuresSearchCancel != null) {
            featuresSearchCancel.setVisibility(View.GONE);
        }
        if (featuresSearchInput != null) {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) {
                imm.hideSoftInputFromWindow(featuresSearchInput.getWindowToken(), 0);
            }
            featuresSearchInput.clearFocus();
            if (!featuresSearchInput.getText().toString().isEmpty()) {
                featuresSearchInput.setText("");
            } else if (wasActive) {
                filterFeaturesSearch("");
            }
        } else if (wasActive) {
            filterFeaturesSearch("");
        }
        if (navigation != null && screen < 3) {
            navigation.setVisibility(View.VISIBLE);
            invalidateDock();
        }
    }

    private void refreshSearchHistory() {
        if (searchHistoryArea == null) return;
        searchHistoryArea.removeAllViews();
        boolean queryEmpty = featuresSearchInput == null
                || featuresSearchInput.getText().toString().trim().isEmpty();
        boolean show = featuresSearchActive && queryEmpty;
        setVisible(searchHistoryArea, show);
        if (!show) return;
        List<String> words = searchHistory();
        LinearLayout card = createTransientCard(searchHistoryArea);
        card.setPadding(dp(16), dp(6), dp(16), dp(16));
        LinearLayout header = ui.horizontal();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(ui.text("最近搜索", 15, ui.primary), new LinearLayout.LayoutParams(0, -2, 1));
        if (!words.isEmpty()) {
            TextView clear = ui.text("清空", 14, ui.accent);
            clear.setPadding(dp(12), dp(10), 0, dp(10));
            clear.setOnClickListener(v -> {
                preferences.edit().remove(SEARCH_HISTORY).apply();
                refreshSearchHistory();
            });
            header.addView(clear);
        }
        card.addView(header);
        if (words.isEmpty()) {
            TextView empty = ui.text("暂无最近搜索", 13.5f, ui.secondary);
            empty.setPadding(0, dp(8), 0, dp(4));
            card.addView(empty);
            return;
        }
        SearchChips chips = new SearchChips();
        card.addView(chips, new LinearLayout.LayoutParams(-1, -2));
        for (String word : words) {
            TextView chip = ui.text(word, 14, ui.primary);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setBackground(ui.shape(ui.selection, 24));
            chip.setOnClickListener(v -> {
                featuresSearchInput.setText(word);
                featuresSearchInput.setSelection(featuresSearchInput.length());
            });
            chips.addView(chip, new ViewGroup.LayoutParams(-2, -2));
        }
    }

    private final class SearchChips extends ViewGroup {
        SearchChips() { super(ControlActivity.this); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            for (int i = 0; i < getChildCount(); i++) {
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }
            setMeasuredDimension(width, resolveSize(flow(width, false), heightSpec));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            flow(r - l, true);
        }

        private int flow(int width, boolean layout) {
            int x = 0, y = 0, line = 0, gap = dp(8);
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                int w = child.getMeasuredWidth(), h = child.getMeasuredHeight();
                if (x > 0 && x + w > width) {
                    x = 0;
                    y += line + gap;
                    line = 0;
                }
                if (layout) child.layout(x, y, x + w, y + h);
                x += w + gap;
                line = Math.max(line, h);
            }
            return y + line;
        }
    }

    private void filterFeaturesSearch(String rawQuery) {
        if (featuresCategoryCard == null || featuresSearchResultsContainer == null) {
            return;
        }
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            refreshSearchHistory();
            featuresCategoryCard.setVisibility(featuresSearchActive ? View.GONE : View.VISIBLE);
            featuresSearchResultsContainer.setVisibility(View.GONE);
            featuresSearchResultsContainer.removeAllViews();
            return;
        }
        setVisible(searchHistoryArea, false);
        featuresCategoryCard.setVisibility(View.GONE);
        featuresSearchResultsContainer.setVisibility(View.VISIBLE);
        featuresSearchResultsContainer.removeAllViews();

        List<FeatureSearchItem> matches = new ArrayList<>();
        for (FeatureSearchItem item : featureSearchIndex) {
            if (!isViewEffectivelyVisible(item.targetView())) {
                continue;
            }
            if (item.title().toLowerCase(Locale.ROOT).contains(query)
                    || item.subtitle().toLowerCase(Locale.ROOT).contains(query)
                    || item.category().toLowerCase(Locale.ROOT).contains(query)) {
                matches.add(item);
            }
        }

        if (matches.isEmpty()) {
            LinearLayout emptyCard = createTransientCard(featuresSearchResultsContainer);
            TextView empty = ui.text("未找到匹配功能", 14.5f, ui.secondary);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(24), dp(16), dp(24));
            emptyCard.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }

        LinearLayout resultsCard = createTransientCard(featuresSearchResultsContainer);
        for (int i = 0; i < matches.size(); i++) {
            FeatureSearchItem item = matches.get(i);
            if (i > 0) {
                resultsCard.addView(ui.divider(16));
            }
            LinearLayout row = paddedRow(12);
            row.setBackground(ui.ripple(14));

            LinearLayout texts = ui.column();
            TextView titleView = ui.text(item.title(), 15.5f, ui.primary);
            titleView.setTypeface(null, Typeface.BOLD);
            texts.addView(titleView);
            if (!item.subtitle().isEmpty()) {
                texts.addView(secondaryNote(item.subtitle()));
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView tag = ui.text(item.category(), 11.5f, ui.accent);
            tag.setPadding(dp(8), dp(3), dp(8), dp(3));
            tag.setBackground(ui.shape(ui.selection, 8));
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-2, -2);
            tagLp.setMarginStart(dp(8));
            tagLp.setMarginEnd(dp(4));
            row.addView(tag, tagLp);
            row.addView(rightIcon(R.drawable.settings_icon_chevron_right, 16));

            row.setOnClickListener(v -> openSearchResult(item));
            resultsCard.addView(row);
        }
    }

    private void openSearchResult(FeatureSearchItem item) {
        if (featuresSearchInput != null) {
            rememberSearch();
        }
        exitFeaturesSearch();
        featureParent = item.pageIndex() == 2 ? 2 : 1;
        navigate(item.pageIndex());
        View page = item.pageIndex() < screens.size() ? screens.get(item.pageIndex()) : null;
        if (page instanceof ScrollView scroll && item.targetView() != null) {
            scroll.post(() -> {
                View target = item.targetView();
                if (target.getVisibility() == View.VISIBLE) {
                    int y = 0;
                    View current = target;
                    while (current != null && current != scroll && current.getParent() instanceof View parent) {
                        y += current.getTop();
                        current = parent;
                    }
                    scroll.smoothScrollTo(0, Math.max(0, y - dp(24)));
                }
                flashTargetRow(target);
            });
        }
    }

    private void flashTargetRow(View target) {
        if (target == null) {
            return;
        }
        final Drawable originalBg = target.getBackground();
        int baseColor = ui.selection;
        ValueAnimator anim = ValueAnimator.ofFloat(1f, 0f);
        anim.setDuration(750L);
        anim.setStartDelay(120L);
        anim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            int alpha = Math.round(Color.alpha(baseColor) * f * 0.85f);
            target.setBackgroundColor(Color.argb(alpha,
                    Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)));
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                target.setBackground(originalBg);
            }
        });
        anim.start();
    }

    private void addFeatureEntry(LinearLayout card, int destination, int iconRes, int badgeColor,
            String summary, boolean withDivider) {
        if (withDivider) {
            card.addView(ui.divider(66));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(16));
        row.setOnClickListener(v -> {
            featureParent = screen;
            navigate(destination);
        });

        FrameLayout badge = ui.iconBadge(iconRes, badgeColor, Color.WHITE, 42, 22, 12);
        LinearLayout.LayoutParams badgeLp = (LinearLayout.LayoutParams) badge.getLayoutParams();
        badgeLp.setMarginEnd(dp(14));
        row.addView(badge);

        LinearLayout texts = ui.column();
        TextView label = ui.text(PAGE_TITLES[destination], 16, ui.primary);
        label.setTypeface(null, Typeface.BOLD);
        texts.addView(label);
        TextView detail = secondaryNote(summary);
        texts.addView(detail);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        row.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        card.addView(row);
    }

    private void buildNotificationsPage(LinearLayout notifications) {
        LinearLayout styleCard = ui.group(notifications);
        styleCardGroup = styleCard;
        String[] notificationChoices = new String[NOTIFICATION_STYLES.length];
        for (int i = 0; i < NOTIFICATION_STYLES.length; i++) {
            notificationChoices[i] = NOTIFICATION_STYLES[i].label;
        }
        styleSelector = addSelectorRow(styleCard, "通知卡片样式",
                null, false,
                anchor -> ui.showChoicePopup(anchor, notificationChoices,
                        Arrays.asList(NOTIFICATION_STYLES).indexOf(selectedStyle), null, index -> {
                            if (index < 0 || index >= NOTIFICATION_STYLES.length) return;
                            Style next = NOTIFICATION_STYLES[index];
                            selectedStyle = next;
                            styleSelector.value.setText(next.label);
                            updateQsThemeVisibility(next);
                            requestStyle(next);
                        }));
        fluidCloudStyleSelector = addSelectorRow(styleCard, "流体云样式",
                null, true,
                anchor -> ui.showChoicePopup(anchor, FLUID_CLOUD_STYLE_CHOICES,
                        choiceIndex(FLUID_CLOUD_STYLE_VALUES, ThemePreferences.readFluidCloudStyle(this)),
                        null, index -> sendControl(
                                controlIntent().putExtra(FLUID_CLOUD_STYLE, FLUID_CLOUD_STYLE_VALUES[index]),
                                "正在保存流体云样式…")));
        lockIslandStyleSelector = addSelectorRow(styleCard, "锁屏岛与卡片样式",
                null, true,
                anchor -> ui.showChoicePopup(anchor, FLUID_CLOUD_STYLE_CHOICES,
                        choiceIndex(FLUID_CLOUD_STYLE_VALUES, ThemePreferences.readLockIslandStyle(this)),
                        null, index -> sendControl(
                                controlIntent().putExtra(LOCK_ISLAND_STYLE, FLUID_CLOUD_STYLE_VALUES[index]),
                                "正在保存锁屏岛与卡片样式…")));
        volumeStyleSelector = addSelectorRow(styleCard, "侧边音量条样式",
                null, true,
                anchor -> ui.showChoicePopup(anchor, VOLUME_STYLE_CHOICES,
                        choiceIndex(VOLUME_STYLE_VALUES, ThemePreferences.readVolumeStyle(this)), null,
                        index -> {
                            if (index < 0 || index >= VOLUME_STYLE_VALUES.length) return;
                            sendControl(controlIntent().putExtra(VOLUME_STYLE, VOLUME_STYLE_VALUES[index]), "正在保存侧边音量条样式…");
                        }));
        powerSliderSelector = addSelectorRow(styleCard, "电源滑块样式",
                null, true,
                anchor -> ui.showChoicePopup(anchor, POWER_SLIDER_CHOICES,
                        choiceIndex(POWER_SLIDER_VALUES, ThemePreferences.readPowerSliderStyle(this)), null,
                        index -> {
                            if (index < 0 || index >= POWER_SLIDER_VALUES.length) return;
                            sendControl(controlIntent().putExtra(POWER_SLIDER_STYLE, POWER_SLIDER_VALUES[index]), "正在保存电源滑块样式…");
                        }));
        controls.addAll(List.of(styleSelector.row, fluidCloudStyleSelector.row, lockIslandStyleSelector.row, volumeStyleSelector.row, powerSliderSelector.row));
        systemUiControls.addAll(List.of(styleSelector.row, fluidCloudStyleSelector.row, lockIslandStyleSelector.row, volumeStyleSelector.row, powerSliderSelector.row));

        LinearLayout styleSpecificOptions = ui.group(notifications);
        styleSpecificOptionsCard = styleSpecificOptions;
        ongoingGradient = optionSwitch(styleSpecificOptions, "启用常驻通知渐变背景",
                "纯色模式下常驻通知同步磁贴渐变背景", ONGOING_SNOWFLAKES, false, false);
        ongoingGradientRow = (View) ongoingGradient.getTag();
        notificationDarkSolid = optionSwitch(styleSpecificOptions, "启用通知卡片深色样式",
                "纯色模式下使用深色卡片底纹与细描边", NOTIFICATION_DARK_SOLID, false, true);
        notificationDarkSolidRow = (View) notificationDarkSolid.getTag();
        notificationDarkSolidDivider = ((ViewGroup) notificationDarkSolidRow).getChildAt(0);

        LinearLayout controlCenterOptions = ui.group(notifications);
        controlCenterOptionsCard = controlCenterOptions;
        qsTheme = optionSwitch(controlCenterOptions, "启用控制中心主题样式",
                "磁贴、媒体卡片与亮度条同步主题外观", QS_THEME, true, false);
        qsThemeRow = (View) qsTheme.getTag();
        tileBlurStyle = switchRow(controlCenterOptions, "启用磁贴模糊样式更改",
                "关闭控制中心主题样式时，为磁贴叠加控制中心背景的模糊质感", true,
                enabled -> sendControl(controlIntent().putExtra(TILE_BLUR_STYLE, enabled), "正在保存磁贴模糊样式更改…"));
        tileBlurStyleRow = (View) tileBlurStyle.getTag();
        qsCornerSelector = addSelectorRow(controlCenterOptions, "控制中心统一圆角",
                null, true,
                anchor -> ui.showChoicePopup(anchor, QS_CORNER_CHOICES,
                        qsCornerIndex(ThemePreferences.readQsCornerRadius(this)), null,
                        index -> {
                            if (index < 0 || index >= QS_CORNER_VALUES.length) return;
                            sendControl(controlIntent().putExtra(QS_CORNER_RADIUS, QS_CORNER_VALUES[index]),
                                "正在应用控制中心圆角…");
                        }));
        qsCornerDivider = ((ViewGroup) qsCornerSelector.wrapper).getChildAt(0);
        controls.add(qsCornerSelector.row);
        systemUiControls.add(qsCornerSelector.row);
        characterArt = switchRow(controlCenterOptions, "启用立绘图装饰",
                "在横幅、磁贴与控制中心叠加人物立绘", true,
                enabled -> sendControl(controlIntent().putExtra(CHARACTER_ART, enabled), "正在保存立绘图装饰设置…"));
        characterArtRow = (View) characterArt.getTag();
        autoBrightnessDim = switchRow(controlCenterOptions, "启用自动亮度明暗指示",
                "自动亮度关闭时压暗亮度条背景", true,
                enabled -> sendControl(controlIntent().putExtra(AUTO_BRIGHTNESS_DIM, enabled), "正在保存自动亮度明暗指示…"));
        autoBrightnessDimRow = (View) autoBrightnessDim.getTag();
        muteVolumeDim = switchRow(controlCenterOptions, "启用静音明暗指示",
                "音量静音时压暗音量条背景以区分状态", true,
                enabled -> sendControl(controlIntent().putExtra(MUTE_VOLUME_DIM, enabled), "正在保存静音明暗指示…"));
        muteVolumeDimRow = (View) muteVolumeDim.getTag();
        largeTileGlow = switchRow(controlCenterOptions, "启用大磁贴光晕样式",
                "为大磁贴、媒体卡与滑块增加光晕描边", true,
                enabled -> sendControl(controlIntent().putExtra(LARGE_TILE_GLOW, enabled), "正在保存大磁贴光晕样式…"));
        largeTileGlowRow = (View) largeTileGlow.getTag();
        tileLiquidGlass = switchRow(controlCenterOptions, "启用控制中心磁贴液态玻璃效果",
                "为控制中心磁贴叠加色散、高光与折射效果，不改变其他样式，参数同步液态玻璃", true,
                enabled -> {
                    updateQsThemeVisibility(selectedStyle);
                    sendControl(controlIntent().putExtra(TILE_LIQUID_GLASS, enabled),
                            "正在保存控制中心磁贴液态玻璃效果…");
                });
        tileLiquidGlassRow = (View) tileLiquidGlass.getTag();
        sliderLiquidEffect = switchRow(controlCenterOptions, "启用滑动条液体效果",
                "控制中心亮度与音量条呈重力感应液体波浪效果", true,
                enabled -> sendControl(controlIntent().putExtra(SLIDER_LIQUID_EFFECT, enabled),
                        "正在保存滑动条液体效果…"));
        sliderLiquidEffectRow = (View) sliderLiquidEffect.getTag();

        LinearLayout notificationOptions = ui.group(notifications);
        notificationOptionsCard = notificationOptions;
        bannerSync = switchRow(notificationOptions, "启用横幅与通知卡片样式同步",
                "悬浮横幅与下拉通知卡片保持一致材质", false,
                enabled -> sendControl(controlIntent().putExtra(BANNER_SYNC, enabled), "正在保存横幅样式…"));
        systemUiControls.addAll(List.of(qsTheme, tileBlurStyle, ongoingGradient, notificationDarkSolid, bannerSync, characterArt,
                autoBrightnessDim, muteVolumeDim, largeTileGlow, tileLiquidGlass, sliderLiquidEffect));
        notificationsEmptyCard = addEmptyStateCard(notifications, "模块未生效或已停用「系统界面」作用域，当前无可用通知与控制中心选项");
    }

    private void buildLockPage(LinearLayout lock) {
        LinearLayout artwork = ui.group(lock);
        cardGroups.add(artwork);
        lockLogoRow = navRow(artwork, "自定义锁屏 Logo", null, false,
                () -> openArtwork(LockArtworkProvider.LOGO));
        lockPhoneRow = navRow(artwork, "自定义锁屏手机图案", "仅作用于锁屏动态立绘", true,
                () -> openArtwork(LockArtworkProvider.PHONE));
        lockArtworkOwnerHint = ui.text("已由独立模块「锁屏外观」接管，请到该模块修改。", 13, ui.secondary);
        lockArtworkOwnerHint.setPadding(dp(4), dp(8), dp(4), dp(8));
        artwork.addView(lockArtworkOwnerHint);
        lockSignature = switchRow(artwork, "启用锁屏签名显示",
                "控制锁屏底部或时钟区个性签名是否显示", true, enabled -> {
                    SharedPreferences art = LockArtworkProvider.preferences(this);
                    int flags = LockArtworkProvider.flags(art);
                    int next = enabled ? flags | LockArtworkProvider.SIGNATURE
                            : flags & ~LockArtworkProvider.SIGNATURE;
                    if (!LockArtworkProvider.save(this, art.edit().putInt(LockArtworkProvider.DISPLAY_FLAGS, next))) {
                        syncing = true;
                        lockSignature.setChecked(!enabled);
                        syncing = false;
                        Toast.makeText(this, "锁屏签名设置保存失败。", Toast.LENGTH_SHORT).show();
                    } else {
                        markThemePresetCustomized();
                    }
                });

        LinearLayout shortcuts = ui.group(lock);
        cardGroups.add(shortcuts);
        lockShortcuts = switchRow(shortcuts, "启用自定义锁屏快捷入口",
                "替换锁屏左下角与右下角快捷入口功能", false,
                enabled -> sendControl(controlIntent().putExtra(LOCK_SHORTCUTS, enabled), "正在保存锁屏快捷入口设置…"));
        shortcutsSelector = addSelectorRow(shortcuts, "锁屏快捷入口功能", null, true,
                this::chooseShortcutSide);
        shortcutsSelector.value.setSingleLine(false);
        shortcutsSelector.value.setMaxLines(2);
        shortcutsSelector.value.setLineSpacing(dp(2), 1f);

        LinearLayout chargingFingerprint = ui.group(lock);
        cardGroups.add(chargingFingerprint);
        lockChargingSelector = addSelectorRow(chargingFingerprint, "锁屏充电动画样式",
                "选择主题充电样式，或还原系统原生动画", false,
                anchor -> {
                    int follow = ThemePreferences.readLockFollow(this);
                    int current = readLockChargingChoice(follow);
                    ui.showChoicePopup(anchor, LOCK_CHARGING_CHOICES, current, null, index -> {
                        boolean nextThemeCharging = index != 1;
                        int nextFollow = index == 2
                                ? (follow | ThemePreferences.FOLLOW_CHARGING)
                                : (follow & ~ThemePreferences.FOLLOW_CHARGING);
                        boolean nextChibi = index == 3;
                        sendControl(controlIntent()
                                        .putExtra(LOCK_THEME_CHARGING, nextThemeCharging)
                                        .putExtra(LOCK_FOLLOW, nextFollow)
                                        .putExtra(CHIBI_CHARGE, nextChibi),
                                "正在保存锁屏充电动画样式…");
                    });
                });
        fingerprintStyleSelector = addSelectorRow(chargingFingerprint, "指纹动效样式",
                "选择屏下指纹动效样式，或还原系统样式", true,
                anchor -> ui.showChoicePopup(anchor, FINGERPRINT_STYLE_CHOICES,
                        readFingerprintStyleChoice(), null, index -> {
                            boolean nextThemeStyle = index != 1;
                            boolean nextAccentFollow = index == 2;
                            sendControl(controlIntent()
                                            .putExtra(FINGERPRINT_THEME_STYLE, nextThemeStyle)
                                            .putExtra(FINGERPRINT_ACCENT_FOLLOW, nextAccentFollow),
                                    "正在保存指纹动效样式…");
                        }));

        LinearLayout motionGroup = ui.group(lock);
        cardGroups.add(motionGroup);
        lockCardShift = switchRow(motionGroup, "启用锁屏卡片位置下移",
                "下移锁屏通知与媒体卡片避免遮挡人物", false,
                enabled -> sendControl(controlIntent().putExtra(LOCK_CARD_SHIFT, enabled), "正在保存锁屏卡片下移设置…"));
        lockBlankTapSelector = addSelectorRow(motionGroup, "点击空白切换壁纸页面",
                null, true,
                this::chooseLockBlankTapPages);
        lockBlankTapSelector.value.setSingleLine(false);
        lockBlankTapSelector.value.setMaxLines(2);
        lockBlankTapSelector.value.setMaxWidth(dp(96));
        lockBlankTapSelector.value.setLineSpacing(dp(2), 1f);
        lockHighRefreshRate = switchRow(motionGroup, "启用锁屏动画高帧率",
                "解除主题引擎 60 帧上限，跟随屏幕刷新率动态调整", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_HIGH_REFRESH_RATE, enabled),
                        "正在保存锁屏动画高帧率设置…"));
        lockEntryAnimation = switchRow(motionGroup, "启用主题锁屏进入动画",
                "关闭后进入主题锁屏页直接显示，不影响滑动动画", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_ENTRY_ANIMATION, enabled),
                        "正在保存主题锁屏进入动画设置…"));
        lockWidgetStyleFollow = switchRow(motionGroup, "启用主题锁屏页面部件样式跟随",
                "锁屏主页与卡片页蓝紫部件跟随全局图标样式", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_WIDGET_STYLE_FOLLOW, enabled),
                        "正在保存主题锁屏页面部件样式跟随设置…"));

        LinearLayout lockPages = ui.group(lock);
        lockPagesCard = lockPages;
        cardGroups.add(lockPages);
        lockPageBgSync = switchRow(lockPages, "启用锁屏页面背景同步",
                "开启后各锁屏页同步主页壁纸，关闭恢复原预设", false,
                enabled -> sendControl(controlIntent().putExtra(LOCK_PAGE_BG_SYNC, enabled), "正在保存锁屏页面背景同步设置…"));
        lockCyclicSwipe = switchRow(lockPages, "启用锁屏循环滑动切换",
                "锁屏右滑改为循环切换页面，不跳出主题", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_CYCLIC_SWIPE, enabled), "正在保存锁屏循环滑动设置…"));
        lockCustomPage = switchRow(lockPages, "启用系统锁屏页面",
                "加入系统锁屏页面并记住上次停留页", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_CUSTOM_PAGE, enabled), "正在保存系统锁屏页面设置…"));
        lockCustomPageRow = (View) lockCustomPage.getTag();
        lockPanoramicAod = switchRow(lockPages, "启用全景息屏样式",
                "需开启息屏显示；系统页用全景，其余用实时画面", true,
                enabled -> sendControl(controlIntent().putExtra(LOCK_PANORAMIC_AOD, enabled),
                        "正在保存全景息屏样式设置…"));
        lockPanoramicAodRow = (View) lockPanoramicAod.getTag();
        systemLockStylesRow = navRow(lockPages, "选择使用的锁屏主题样式",
                "选择本机系统主题的锁屏页面样式", true, () -> openThemePicker(PICKER_MODE_LOCK_STYLE, 4));
        LinearLayout pageManagerWrapper = ui.column();
        pageManagerWrapper.addView(ui.divider(4));
        LinearLayout pageManagerRow = paddedRow(12);
        pageManagerRow.setBackground(ui.ripple(14));
        LinearLayout pageManagerTexts = ui.column();
        pageManagerTexts.addView(ui.text("锁屏页面管理", 16, ui.primary));
        lockPageManagerNote = secondaryNote("");
        pageManagerTexts.addView(lockPageManagerNote);
        pageManagerRow.addView(pageManagerTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        pageManagerRow.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        pageManagerRow.setOnClickListener(this::chooseLockPageOrder);
        pageManagerWrapper.addView(pageManagerRow);
        lockPages.addView(pageManagerWrapper);
        lockPageManagerRow = pageManagerRow;
        controls.addAll(List.of(lockChargingSelector.row, lockBlankTapSelector.row, lockPageManagerRow));
        systemUiControls.addAll(List.of(lockShortcuts, lockChargingSelector.row,
                fingerprintStyleSelector.row,
                lockPageBgSync, lockCardShift, lockBlankTapSelector.row, lockHighRefreshRate,
                lockEntryAnimation, lockWidgetStyleFollow, lockCyclicSwipe, lockCustomPage, lockPanoramicAod,
                systemLockStylesRow, lockPageManagerRow));
        lockEmptyCard = addEmptyStateCard(lock, "模块未生效或已停用「系统界面」作用域，当前无可用锁屏选项");
    }

    private void appearanceControls(LinearLayout wallpaper, LinearLayout themePage, LinearLayout iconPage, LinearLayout module) {
        LinearLayout page = ui.group(wallpaper);
        wallpaperCard = page;
        cardGroups.add(page);
        globalAdaptation = switchRow(page, "启用全局适配",
                "同步适配独立二级设置页背景，关闭仅适配核心应用", false,
                enabled -> sendControl(controlIntent().putExtra(GLOBAL_ADAPTATION, enabled), "正在保存全局适配设置…"));
        backgroundModeSelector = addSelectorRow(page, "全局页面背景",
                null, true,
                anchor -> chooseSurface(anchor, false, -1));
        pagePresetSelector = addSelectorRow(page, "选择预设壁纸",
                null, true,
                anchor -> ui.showChoicePopup(anchor, CustomWallpaperStore.PRESET_TITLES,
                        ThemePreferences.readPagePresetWallpaper(this), null,
                        index -> sendControl(controlIntent().putExtra(PAGE_PRESET_WALLPAPER, index),
                                "正在保存预设壁纸…")));
        pageCustomWallpaperSelector = addSelectorRow(page, "选择使用的主题壁纸",
                null, true,
                anchor -> openThemePicker(PICKER_MODE_PAGE_WALLPAPER, WALLPAPER_PAGE));
        scopeBackgroundsSelector = addSelectorRow(page, "按作用域设置页面背景", null, true,
                anchor -> chooseScopeSurface(anchor, false, PAGE_SCOPES));
        backgroundParamsRow = navRow(page, "背景参数调整",
                "微调模糊、亮度、对比度、饱和度与透明度", true, () -> {
                    loadBackgroundSliders(surfaces.params());
                    navigate(BACKGROUND_PARAMS_PAGE);
                });

        LinearLayout desktopGroup = ui.group(wallpaper);
        cardGroups.add(desktopGroup);
        desktopBgModeSelector = addSelectorRow(desktopGroup, "选择桌面背景",
                null, false,
                anchor -> ui.showChoicePopup(anchor, BACKGROUND_CHOICES,
                        ThemePreferences.readDesktopBgMode(this), null,
                        index -> sendControl(controlIntent().putExtra(DESKTOP_BG_MODE, index),
                                "正在保存桌面背景模式…")));
        desktopBgPresetSelector = addSelectorRow(desktopGroup, "选择桌面预设壁纸",
                null, true,
                anchor -> ui.showChoicePopup(anchor, CustomWallpaperStore.PRESET_TITLES,
                        ThemePreferences.readDesktopBgPreset(this), null,
                        index -> sendControl(controlIntent().putExtra(DESKTOP_BG_PRESET, index),
                                "正在保存桌面预设壁纸…")));
        desktopBgCustomSelector = addSelectorRow(desktopGroup, "选择使用的主题壁纸",
                null, true,
                anchor -> openThemePicker(PICKER_MODE_DESKTOP_WALLPAPER, WALLPAPER_PAGE));

        LinearLayout landscapeGroup = ui.group(wallpaper);
        cardGroups.add(landscapeGroup);
        immersive = switchRow(landscapeGroup, "启用横屏壁纸放大",
                "横屏壁纸以人物为主体进行放大裁剪填充", false,
                enabled -> requestAppearance(new RenderOptions(appearance.perScope(), appearance.colorEnabled(),
                        appearance.colorMode(), appearance.color(), enabled, appearance.overrides())));
        immersiveRow = (View) immersive.getTag();
        scopeLandscapeSelector = addSelectorRow(landscapeGroup, "按作用域设置横屏模式", null, true,
                anchor -> chooseScopeLandscape(anchor, PAGE_SCOPES));
        phoneArt = switchRow(landscapeGroup, "启用手机图案显示",
                "关闭后隐藏壁纸与卡片中的手机图案", true,
                enabled -> sendControl(controlIntent().putExtra(PHONE_ART, enabled), "正在保存手机图案显示设置…"));

        LinearLayout chibiEffectGroup = ui.group(wallpaper);
        cardGroups.add(chibiEffectGroup);
        chibiWallpaperSelector = addSelectorRow(chibiEffectGroup, "Q 版壁纸",
                "切到卡片页时，桌面与页面背景切换为 Q 版样式", false,
                anchor -> ui.showChoicePopup(anchor, CHIBI_WALLPAPER_CHOICES,
                        readChibiWallpaperChoice(), null, index -> {
                            boolean nextEnabled = index != 1;
                            boolean nextFollow = index == 2;
                            sendControl(controlIntent()
                                            .putExtra(CHIBI_WALLPAPER_ENABLED, nextEnabled)
                                            .putExtra(CHIBI_WALLPAPER_FOLLOW, nextFollow),
                                    "正在保存 Q 版壁纸设置…");
                        }));
        wallpaperEffectSelector = addSelectorRow(chibiEffectGroup, "壁纸动态特效",
                "控制锁屏与桌面壁纸动态特效的显示与样式", true,
                anchor -> ui.showChoicePopup(anchor, WALLPAPER_EFFECT_CHOICES,
                        readWallpaperEffectChoice(), null, index -> {
                            boolean nextEnabled = index != 1;
                            int nextEffect = index >= 2 ? index - 1 : ThemePreferences.WALLPAPER_EFFECT_DEFAULT;
                            sendControl(controlIntent()
                                            .putExtra(WALLPAPER_EFFECT_ENABLED, nextEnabled)
                                            .putExtra(WALLPAPER_EFFECT, nextEffect),
                                    "正在保存壁纸动态特效…");
                        }));
        wallpaperEmptyCard = addEmptyStateCard(wallpaper, "模块未生效或已停用相关作用域，当前无可用壁纸选项");

        LinearLayout theme = ui.group(themePage);
        themeCard = theme;
        cardGroups.add(theme);
        cardModeSelector = addSelectorRow(theme, "全局卡片样式",
                null, false,
                anchor -> chooseSurface(anchor, true, -1));
        scopeCardsSelector = addSelectorRow(theme, "按作用域设置卡片样式", null, true,
                anchor -> chooseScopeSurface(anchor, true, CARD_SCOPES));

        iconPreview = new IconPreview();
        lastResumedIconPackFingerprint = GlobalIconStyle.currentIconPackProfile(this).fingerprint;
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, -2);
        previewParams.bottomMargin = dp(12);
        iconPage.addView(iconPreview, previewParams);
        iconGroup = ui.group(iconPage);
        cardGroups.add(iconGroup);
        iconStyleSelector = addSelectorRow(iconGroup, "全局图标样式",
                null, false,
                anchor -> { if (!GlobalIconStyle.currentIconPackProfile(this).supportsZipStyle()) return; ui.showChoicePopup(anchor, ICON_STYLE_CHOICES,
                        ThemePreferences.readIconStyle(this), null,
                        index -> sendControl(controlIntent().putExtra(ICON_STYLE, index),
                                "正在保存全局图标样式…")); });
        customIconStyleSelector = addSelectorRow(iconGroup, "自定义图标样式",
                null, true,
                anchor -> navigate(ICON_CUSTOM_STYLE_PAGE));

        LinearLayout iconParamsWrapper = ui.column();
        iconParamsWrapper.addView(ui.divider(4));
        LinearLayout iconSlidersBody = ui.column();
        iconSlidersBody.setPadding(dp(12), dp(8), dp(12), dp(4));

        TextView thirdPartyGroupTitle = ui.text("第三方图标排版", 11.5f, ui.secondary);
        thirdPartyGroupTitle.setPadding(dp(2), 0, 0, dp(4));
        iconSlidersBody.addView(thirdPartyGroupTitle, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout iconRow1 = sliderRow(iconSlidersBody);
        thirdPartyIconRadiusSlider = iconParamSlider(iconRow1, "显示比例",
                ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT, ThemePreferences.THIRD_PARTY_ICON_RADIUS_MAX,
                false, v -> v == ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT
                        ? "默认 (54%)"
                        : Math.round(IconMatte.fillRatio(v, 1f) * 100f) + "%");
        thirdPartyIconCropSlider = iconParamSlider(iconRow1, "裁剪比例",
                Math.round(ThemePreferences.THIRD_PARTY_ICON_CROP_MIN * 100f),
                Math.round(ThemePreferences.THIRD_PARTY_ICON_CROP_MAX * 100f),
                true, v -> v + "%");
        LinearLayout iconRowScale = sliderRow(iconSlidersBody);
        thirdPartyIconScaleSlider = iconParamSlider(iconRowScale, "缩放比例",
                Math.round(ThemePreferences.THIRD_PARTY_ICON_SCALE_MIN * 100f),
                Math.round(ThemePreferences.THIRD_PARTY_ICON_SCALE_MAX * 100f),
                false, v -> v + "%");

        View sliderSectionDivider = ui.divider(0);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, 1);
        divLp.topMargin = dp(4);
        divLp.bottomMargin = dp(8);
        iconSlidersBody.addView(sliderSectionDivider, divLp);

        TextView globalGroupTitle = ui.text("全局质感与色彩", 11.5f, ui.secondary);
        globalGroupTitle.setPadding(dp(2), 0, 0, dp(4));
        iconSlidersBody.addView(globalGroupTitle, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout iconRowEffect = sliderRow(iconSlidersBody);
        thirdPartyIconGlossSlider = iconParamSlider(iconRowEffect, "高光强度",
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_MIN,
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_MAX,
                false, v -> v + "%");
        thirdPartyIconGradientSlider = iconParamSlider(iconRowEffect, "渐变强度",
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_MIN,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_MAX,
                true, v -> v + "%");
        LinearLayout iconRowHue = sliderRow(iconSlidersBody);
        thirdPartyIconHueSlider = iconParamSlider(iconRowHue, "渐变色相",
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_MIN,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_MAX,
                false, v -> v == 0 ? "默认" : v + "°");
        iconParamsWrapper.addView(iconSlidersBody, new LinearLayout.LayoutParams(-1, -2));
        addMaterialResetFooter(iconParamsWrapper, this::resetIconSlidersToDefault);
        iconGroup.addView(iconParamsWrapper, new LinearLayout.LayoutParams(-1, -2));
        iconParamsContainer = iconParamsWrapper;

        LinearLayout colorDarkGroup = ui.group(themePage);
        cardGroups.add(colorDarkGroup);
        colorModeSelector = addSelectorRow(colorDarkGroup, "全局主题色来源",
                null, false,
                anchor -> chooseColor(anchor, -1));
        scopeColorsSelector = addSelectorRow(colorDarkGroup, "按作用域选择主题色来源", null, true,
                anchor -> chooseScopeColor(anchor, PAGE_SCOPES));
        darkTheme = optionSwitch(colorDarkGroup, "启用深色模式",
                "跟随系统深色模式自动切换深色壁纸与卡片外观", DARK_THEME, false, true);

        LinearLayout componentGroup = ui.group(themePage);
        cardGroups.add(componentGroup);
        otaCard = switchRow(componentGroup, "启用主题 OTA 卡片",
                "在「关于本机」替换为飘雪星光版本卡片", false,
                checked -> sendControl(controlIntent().putExtra(OTA_CARD, checked), "正在保存主题 OTA 卡片设置…"));
        browserHideSearchCard = switchRow(componentGroup, "启用隐藏浏览器上方搜索卡片",
                "隐藏浏览器「搜索+」上方搜索卡片，保留原点击", true,
                checked -> sendControl(controlIntent().putExtra(BROWSER_HIDE_SEARCH_CARD, checked),
                        "正在保存浏览器搜索卡片隐藏设置…"));
        cardClockThemeGradient = switchRow(componentGroup, "启用主题卡片时钟渐变跟随",
                "桌面「时间」卡片时钟底板渐变跟随当前主题色", true,
                checked -> sendControl(controlIntent().putExtra(CARD_CLOCK_THEME_GRADIENT, checked),
                        "正在保存主题卡片时钟渐变跟随设置…"));
        themeEmptyCard = addEmptyStateCard(themePage, "模块未生效或已停用相关作用域，当前无可用系统界面选项");
        iconEmptyCard = addEmptyStateCard(iconPage, "模块未生效或已停用相关作用域，当前无可用图标选项");

        section(module, "界面外观");
        LinearLayout uiAppearance = ui.group(module);
        LinearLayout uiThemeRow = paddedRow(12);
        uiThemeRow.setBackground(ui.ripple(14));
        uiThemeRow.addView(monochromeBadge(R.drawable.settings_icon_artwork));
        uiThemeRow.addView(ui.text("模块主题配色", 16, ui.primary), new LinearLayout.LayoutParams(0, -2, 1f));
        uiThemeValue = ui.text("", 14, ui.secondary);
        uiThemeValue.setSingleLine(true);
        uiThemeValue.setEllipsize(TextUtils.TruncateAt.END);
        uiThemeValue.setGravity(Gravity.END);
        LinearLayout.LayoutParams uiValLp = new LinearLayout.LayoutParams(-2, -2);
        uiValLp.setMarginStart(dp(10));
        uiThemeRow.addView(uiThemeValue, uiValLp);
        uiThemeRow.addView(rightIcon(R.drawable.settings_icon_unfold, 16));
        uiThemeRow.setOnClickListener(this::chooseUiTheme);
        uiAppearance.addView(uiThemeRow);

        uiAppearance.addView(ui.divider(56));
        LinearLayout uiBgRow = paddedRow(12);
        uiBgRow.setBackground(ui.ripple(14));
        uiBgRow.addView(monochromeBadge(R.drawable.settings_icon_background));
        uiBgRow.addView(ui.text("模块页面背景", 16, ui.primary), new LinearLayout.LayoutParams(0, -2, 1f));
        uiBgValue = ui.text("", 14, ui.secondary);
        uiBgValue.setSingleLine(true);
        uiBgValue.setEllipsize(TextUtils.TruncateAt.END);
        uiBgValue.setGravity(Gravity.END);
        LinearLayout.LayoutParams uiBgLp = new LinearLayout.LayoutParams(-2, -2);
        uiBgLp.setMarginStart(dp(10));
        uiBgRow.addView(uiBgValue, uiBgLp);
        uiBgRow.addView(rightIcon(R.drawable.settings_icon_unfold, 16));
        uiBgRow.setOnClickListener(this::chooseUiBackground);
        uiAppearance.addView(uiBgRow);

        scopesSectionHeader = section(module, "作用域");
        scopesSectionCard = ui.group(module);
        scopeCustomization = iconSwitchRow(scopesSectionCard, R.drawable.settings_icon_scope, "启用作用域自定义",
                "单独开关应用作用域并覆盖卡片与背景",
                enabled -> requestAppearance(new RenderOptions(enabled, appearance.colorEnabled(),
                        appearance.colorMode(), appearance.color(), appearance.immersive(), appearance.overrides())));

        scopeModDrawer = addDrawerRow(scopesSectionCard, R.drawable.settings_icon_apps, "启用模块修改的作用域", null, true,
                this::toggleScopeModifications);
        disableFlagSecureDivider = ui.divider(56);
        scopesSectionCard.addView(disableFlagSecureDivider);
        disableFlagSecure = iconSwitchRow(scopesSectionCard, R.drawable.settings_icon_screenshot_shield, "启用屏蔽截屏保护",
                "移除模块作用域内界面的防截屏限制",
                enabled -> sendControl(controlIntent().putExtra(DISABLE_FLAG_SECURE, enabled),
                        "正在保存屏蔽截屏保护设置…"));
        disableScreenRecordProtectDivider = ui.divider(56);
        scopesSectionCard.addView(disableScreenRecordProtectDivider);
        disableScreenRecordProtect = iconSwitchRow(scopesSectionCard, R.drawable.settings_icon_screen_record, "启用屏蔽录屏保护",
                "解除锁屏与作用域内界面的录屏黑屏保护",
                enabled -> sendControl(controlIntent().putExtra(DISABLE_SCREEN_RECORD_PROTECT, enabled),
                        "正在保存屏蔽录屏保护设置…"));

        section(module, "配置管理");
        LinearLayout configGroup = ui.group(module);
        addMoreActionRow(configGroup, R.drawable.settings_icon_export, "导出配置",
                "将当前全部模块设置导出为 JSON 文件", false, this::exportConfig);
        addMoreActionRow(configGroup, R.drawable.settings_icon_import, "导入配置",
                "从 JSON 配置文件恢复全部模块设置", true, this::importConfig);
        addMoreActionRow(configGroup, R.drawable.settings_icon_reset, "恢复默认设置",
                "重置通知、锁屏、壁纸、主题与作用域", true, this::confirmResetDefaults);

        section(module, "维护");
        LinearLayout maintenance = ui.group(module);
        restartDrawer = addDrawerRow(maintenance, R.drawable.settings_icon_restart, "重启作用域",
                "按勾选重启系统界面、设置等作用域", false,
                this::toggleRestartScopes);
        maintenance.addView(ui.divider(56));
        LinearLayout logsRow = paddedRow(12);
        logsRow.setBackground(ui.ripple(14));
        logsRow.addView(monochromeBadge(R.drawable.settings_icon_logs));
        LinearLayout logsTexts = ui.column();
        logsTexts.addView(ui.text("运行日志", 16, ui.primary));
        logsTexts.addView(secondaryNote("查看模块运行日志与报错，支持保存分享"));
        logsRow.addView(logsTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        logsRow.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        logsRow.setOnClickListener(v -> {
            featureParent = 2;
            navigate(RUNTIME_LOGS_PAGE);
            refreshRuntimeLogs();
        });
        maintenance.addView(logsRow);
        if (BuildConfig.DEBUG) {
            maintenance.addView(ui.divider(56));
            testModeSwitch = iconSwitchRow(maintenance, R.drawable.settings_icon_module, "启用测试模式",
                    "跳过模块更新弹窗，并显示作用域自定义、全局适配与截屏/录屏解限", enabled -> {
                        if (preferences != null) {
                            preferences.edit().putBoolean(PREF_TEST_MODE, enabled).apply();
                        }
                        if (shouldBypassStaleScopeDialog()) {
                            if (staleScopeDialog != null && staleScopeDialog.isShowing()) {
                                staleScopeDialog.dismiss();
                            }
                        } else if (staleScopeRequired) {
                            showStaleScopeDialog(null);
                        }
                        if (!enabled) {
                            boolean resetFlag = ThemePreferences.readDisableFlagSecure(this);
                            boolean resetRecord = ThemePreferences.readDisableScreenRecordProtect(this);
                            boolean resetGlobal = !ThemePreferences.readGlobalAdaptation(this);
                            boolean resetPerScope = appearance != null && appearance.perScope();
                            if (resetFlag || resetRecord || resetGlobal || resetPerScope) {
                                Intent resetIntent = controlIntent();
                                if (resetFlag) {
                                    resetIntent.putExtra(DISABLE_FLAG_SECURE, false);
                                }
                                if (resetRecord) {
                                    resetIntent.putExtra(DISABLE_SCREEN_RECORD_PROTECT, false);
                                }
                                if (resetGlobal) {
                                    resetIntent.putExtra(GLOBAL_ADAPTATION, true);
                                }
                                if (resetPerScope) {
                                    RenderOptions flattened = new RenderOptions(false, appearance.colorEnabled(),
                                            appearance.colorMode(), appearance.color(), appearance.immersive(),
                                            appearance.overrides());
                                    appearance = flattened;
                                    resetIntent.putExtra(RENDER_OPTIONS, flattened.encode());
                                }
                                sendControl(resetIntent, "正在还原测试模式开关…");
                            }
                        }
                        updateAppearance();
                        updateScopeHealthUi(false);
                    });
            syncing = true;
            testModeSwitch.setChecked(isTestModeEnabled());
            syncing = false;
        }
        maintenance.addView(ui.divider(56));
        LinearLayout aboutRow = paddedRow(12);
        aboutRow.setBackground(ui.ripple(14));
        aboutRow.addView(monochromeBadge(R.drawable.settings_icon_info));
        LinearLayout aboutTexts = ui.column();
        aboutTexts.addView(ui.text("关于模块", 16, ui.primary));
        aboutTexts.addView(secondaryNote("ColorTE 版本信息、源码与作者主页"));
        aboutRow.addView(aboutTexts, new LinearLayout.LayoutParams(0, -2, 1f));
        aboutRow.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        aboutRow.setOnClickListener(v -> {
            featureParent = 2;
            navigate(ABOUT_PAGE);
        });
        maintenance.addView(aboutRow);
    }

    private void invalidateDock() {
        if (!drawingDockBackdrop && navigation != null && navigation.getVisibility() == View.VISIBLE) {
            navigation.invalidate();
        }
    }

    private void buildNavigationDock(FrameLayout pageHost) {
        navigation = new LiquidGlassDockLayout();
        navigation.setPadding(dp(8), dp(6), dp(8), dp(6));
        navigation.setElevation(dp(12));
        navigation.setClipToOutline(true);
        navigation.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() * 0.5f);
            }
        });
        int[] tabIcons = {R.drawable.settings_icon_home, R.drawable.settings_icon_features,
                R.drawable.settings_icon_module};
        String[] tabLabels = {"首页", "功能", "更多"};
        for (int i = 0; i < tabLabels.length; i++) {
            final int destination = i;
            LinearLayout container = ui.column();
            container.setGravity(Gravity.CENTER);
            container.setPadding(0, dp(6), 0, dp(6));
            container.setClipChildren(true);
            container.setClipToPadding(true);
            container.setContentDescription(tabLabels[i]);
            container.setOnClickListener(v -> navigate(destination));

            ImageView icon = new ImageView(this);
            icon.setImageResource(tabIcons[i]);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            container.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));

            TextView label = ui.text(tabLabels[i], 12, ui.secondary);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setMaxLines(1);
            label.setEllipsize(null);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-2, -2);
            labelLp.topMargin = dp(2);
            container.addView(label, labelLp);

            LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(0, -2, 1);
            placement.setMarginStart(dp(3));
            placement.setMarginEnd(dp(3));
            navigation.addView(container, placement);
            tabs.add(new TabHolder(container, icon, label));
        }
        FrameLayout.LayoutParams dock = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        dock.setMarginStart(dp(20));
        dock.setMarginEnd(dp(20));
        dock.bottomMargin = dp(14);
        pageHost.addView(navigation, dock);
    }

    private LinearLayout paddedRow(int verticalDp) {
        LinearLayout row = ui.horizontal();
        row.setPadding(dp(6), dp(verticalDp), dp(6), dp(verticalDp));
        row.setMinimumHeight(dp(50));
        return row;
    }

    private FrameLayout monochromeBadge(int iconRes) {
        FrameLayout badge = ui.iconBadge(iconRes, ui.selection, ui.accent, 34, 18, 10);
        LinearLayout.LayoutParams badgeLp = (LinearLayout.LayoutParams) badge.getLayoutParams();
        badgeLp.setMarginEnd(dp(12));
        monochromeBadges.add(badge);
        return badge;
    }

    private ImageView rightIcon(int iconRes, int sizeDp) {
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(ui.secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        lp.setMarginStart(dp(6));
        icon.setLayoutParams(lp);
        return icon;
    }

    private TextView secondaryNote(String note) {
        TextView view = ui.text(note, 12.5f, ui.secondary);
        view.setMaxLines(2);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setPadding(0, dp(2), 0, 0);
        return view;
    }

    private TextView infoIconRow(LinearLayout card, int iconRes, String label, String value) {
        LinearLayout row = paddedRow(11);
        row.addView(monochromeBadge(iconRes));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        texts.addView(titleView);
        TextView detail = ui.text(value, 13.5f, ui.secondary);
        detail.setPadding(0, dp(2), 0, 0);
        detail.setMaxLines(2);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(detail);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);
        return detail;
    }

    private Switch iconSwitchRow(LinearLayout card, int iconRes, String label, String note,
            Consumer<Boolean> change) {
        LinearLayout row = paddedRow(11);
        row.addView(monochromeBadge(iconRes));
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 16, ui.primary));
        if (note != null) {
            TextView noteView = secondaryNote(note);
            noteView.setTag("row_note");
            texts.addView(noteView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch toggle = createStyledSwitch(change);
        toggle.setTag(row);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(-2, -2);
        swLp.setMarginStart(dp(10));
        row.addView(toggle, swLp);
        row.setOnClickListener(v -> {
            if (toggle.isEnabled()) {
                toggle.performClick();
            }
        });
        card.addView(row);
        return toggle;
    }

    private Switch switchRow(LinearLayout card, String label, String note, boolean withDivider,
            Consumer<Boolean> change) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(11);
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 16, ui.primary));
        if (note != null) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch toggle = createStyledSwitch(change);
        toggle.setTag(wrapper);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(-2, -2);
        swLp.setMarginStart(dp(10));
        row.addView(toggle, swLp);
        row.setOnClickListener(v -> {
            if (toggle.isEnabled()) {
                toggle.performClick();
            }
        });
        wrapper.addView(row);
        card.addView(wrapper);
        return toggle;
    }

    private Switch createStyledSwitch(Consumer<Boolean> change) {
        Switch toggle = new Switch(this);
        ui.styleSwitchColors(toggle);
        toggle.setOnCheckedChangeListener((view, checked) -> {
            if (!syncing) {
                change.accept(checked);
            }
        });
        controls.add(toggle);
        styledSwitches.add(toggle);
        return toggle;
    }

    private View navRow(LinearLayout card, String label, String note, boolean withDivider, Runnable action) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 16, ui.primary));
        if (note != null) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        row.setOnClickListener(v -> action.run());
        wrapper.addView(row);
        card.addView(wrapper);
        controls.add(row);
        return wrapper;
    }

    private SelectorHolder addSelectorRow(LinearLayout card, String label, String note, boolean withDivider,
            Consumer<View> onTap) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        TextView noteView = null;
        if (note != null) {
            noteView = secondaryNote(note);
            texts.addView(noteView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("", 13.5f, ui.secondary);
        value.setSingleLine(true);
        value.setMaxWidth(dp(144));
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-2, -2);
        valLp.setMarginStart(dp(8));
        row.addView(value, valLp);

        row.addView(rightIcon(R.drawable.settings_icon_unfold, 16));
        row.setOnClickListener(v -> onTap.accept(row));
        wrapper.addView(row);
        card.addView(wrapper);
        controls.add(row);
        return new SelectorHolder(wrapper, row, value, noteView);
    }

    private SelectorHolder addIconSelectorRow(LinearLayout card, int iconRes, String label, String note,
            Consumer<View> onTap) {
        LinearLayout wrapper = ui.column();
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        row.addView(monochromeBadge(iconRes));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        TextView noteView = null;
        if (note != null) {
            noteView = secondaryNote(note);
            texts.addView(noteView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("", 13.5f, ui.secondary);
        value.setSingleLine(true);
        value.setMaxWidth(dp(144));
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-2, -2);
        valLp.setMarginStart(dp(8));
        row.addView(value, valLp);

        row.addView(rightIcon(R.drawable.settings_icon_unfold, 16));
        row.setOnClickListener(v -> onTap.accept(row));
        wrapper.addView(row);
        card.addView(wrapper);
        controls.add(row);
        return new SelectorHolder(wrapper, row, value, noteView);
    }

    private ExpandableMultiSelect addDrawerRow(LinearLayout card, int iconRes, String label, String note,
            boolean withDivider, Runnable onTap) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(iconRes != 0 ? 56 : 4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        if (iconRes != 0) {
            row.addView(monochromeBadge(iconRes));
        }
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        if (note != null) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("", 13.5f, ui.secondary);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-2, -2);
        valLp.setMarginStart(dp(6));
        row.addView(value, valLp);

        FrameLayout endSlot = new FrameLayout(this);
        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(-2, -2);
        endLp.setMarginStart(dp(6));
        row.addView(endSlot, endLp);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.settings_icon_chevron_right);
        arrow.setImageTintList(ColorStateList.valueOf(ui.secondary));
        arrow.setRotation(90f);
        endSlot.addView(arrow, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        row.setOnClickListener(v -> onTap.run());
        wrapper.addView(row);
        ExpandableMultiSelect drawer = new ExpandableMultiSelect(wrapper, row, value, endSlot, arrow);
        drawers.add(drawer);
        card.addView(wrapper);
        controls.add(row);
        return drawer;
    }

    private Switch optionSwitch(LinearLayout content, String label, String note, String key,
            boolean fallback, boolean withDivider) {
        Boolean stored = DARK_THEME.equals(key) ? ThemePreferences.read(this)
                : ThemePreferences.readNotificationOption(this, key);
        Switch option = switchRow(content, label, note, withDivider, checked -> {
            preferences.edit().putBoolean(key, checked).apply();
            if (QS_THEME.equals(key)) {
                updateQsThemeVisibility(selectedStyle);
            }
            requestStyle(null);
        });
        boolean previous = syncing;
        syncing = true;
        option.setChecked(stored != null ? stored : preferences.getBoolean(key, fallback));
        syncing = previous;
        return option;
    }

    private String appVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName + " (" + info.getLongVersionCode() + ")";
        } catch (PackageManager.NameNotFoundException unavailable) {
            return "版本未知";
        }
    }

    private String appVersionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "版本未知";
        } catch (PackageManager.NameNotFoundException unavailable) {
            return "版本未知";
        }
    }

    private String aboutVersionText() {
        String tag = getString(R.string.about_version_tag).trim();
        return tag.isEmpty()
                ? "版本: " + appVersionName()
                : "版本: " + appVersionName() + " " + tag;
    }

    private void readDevice() {
        new Thread(() -> {
            DeviceStatus.Device device = DeviceStatus.read();
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    deviceModel.setText(device.model());
                    deviceSystem.setText(device.version());
                    deviceBuild.setText(device.build());
                    if (deviceDisplayId != null) deviceDisplayId.setText(device.displayId());
                    if (deviceBaseband != null) deviceBaseband.setText(device.baseband());
                    if (deviceKernel != null) deviceKernel.setText(device.kernel());
                    if (deviceSecurityPatch != null) deviceSecurityPatch.setText(device.securityPatch());
                    if (deviceHardware != null) deviceHardware.setText(device.hardware());
                    if (deviceEntryNote != null) {
                        deviceEntryNote.setText(formatDeviceEntryNote(device.summary()));
                    }
                }
            });
        }, "NotificationGlass device info").start();
    }

    private static String formatDeviceEntryNote(String baseSummary) {
        return ThemePreferences.isTestedDeviceBuild(android.os.Build.MODEL, android.os.Build.DISPLAY)
                ? baseSummary : baseSummary + " · 非实测机型";
    }

    private void openArtwork(String page) {
        if (LockArtworkOwner.isManagedByStandalone(this)) {
            standaloneArtwork = true;
            updateControlAvailability();
            return;
        }
        Intent intent = new Intent(this, LockArtworkActivity.class)
                .putExtra(LockArtworkActivity.PAGE, page);
        int themeMode = readUiThemeMode();
        int baseColor = themeMode == UI_THEME_CUSTOM ? readUiCustomColor() : resolveThemeColor();
        intent.putExtra(LockArtworkActivity.EXTRA_UI_THEME_MODE, themeMode);
        intent.putExtra(LockArtworkActivity.EXTRA_UI_THEME_COLOR, baseColor);
        int bgMode = readUiBgMode();
        intent.putExtra(LockArtworkActivity.EXTRA_UI_BG_MODE, bgMode);
        if (bgMode == SurfaceOptions.COLOR) {
            int solid = LockWallpaper.resolvePageColor(baseColor, ui.dark);
            int cardSurface = ui.dark ? 0xe0212331 : 0xecffffff;
            intent.putExtra(LockArtworkActivity.EXTRA_UI_BG_COLOR, solid);
            intent.putExtra(LockArtworkActivity.EXTRA_UI_CARD_COLOR, cardSurface);
            intent.putExtra(LockArtworkActivity.EXTRA_UI_BAR_COLOR, solid);
            intent.putExtra(LockArtworkActivity.EXTRA_UI_LIGHT_BARS, Color.luminance(solid) > 0.45f);
        } else if (bgMode == SurfaceOptions.LOCK) {
            int desktopMode = ThemePreferences.readDesktopBgMode(this);
            if (desktopMode == SurfaceOptions.COLOR) {
                int solid = LockWallpaper.resolvePageColor(baseColor, ui.dark);
                int cardSurface = ui.dark ? 0xe0212331 : 0xecffffff;
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BG_MODE, SurfaceOptions.COLOR);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BG_COLOR, solid);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_CARD_COLOR, cardSurface);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BAR_COLOR, solid);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_LIGHT_BARS, Color.luminance(solid) > 0.45f);
            } else {
                int variant = currentWallpaperVariant();
                boolean showPhone = ThemePreferences.readPhoneArt(this);
                boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
                boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(this);
                boolean chibiFollow = variant == 3 && chibiEnabled && ThemePreferences.readChibiWallpaperFollow(this);
                int pVariant = chibiFollow ? currentPortraitVariant() : -1;
                SurfaceOptions.BackgroundParams params = surfaces != null
                        ? surfaces.params() : SurfaceOptions.BackgroundParams.STANDARD;
                int cardSurface = ui.dark ? 0xd4212331 : 0xe0ffffff;
                int barTint = SettingsUi.blend(ui.background, baseColor, ui.dark ? 0.32f : 0.22f);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_CARD_COLOR, cardSurface);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BAR_COLOR, barTint);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_LIGHT_BARS, !ui.dark);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BLUR_DP,
                        LockWallpaper.MAX_LAYER_BLUR_DP * params.layerBlur() / 100f);
                intent.putExtra(LockArtworkActivity.EXTRA_UI_BRIGHTNESS, params.brightness());
                intent.putExtra(LockArtworkActivity.EXTRA_UI_CONTRAST, params.contrast());
                intent.putExtra(LockArtworkActivity.EXTRA_UI_SATURATION, params.saturation());
                if (desktopMode == SurfaceOptions.CUSTOM || desktopMode == SurfaceOptions.PRESET
                        || (chibiFollow && (pVariant == 1 || pVariant == 2))) {
                    Bitmap followBmp = loadUiBackgroundWallpaper();
                    if (followBmp != null && !followBmp.isRecycled()) {
                        File cachedFile = new File(getCacheDir(), "ng_ui_bg_wallpaper.png");
                        try (java.io.FileOutputStream out = new java.io.FileOutputStream(cachedFile)) {
                            if (followBmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                                intent.putExtra(LockArtworkActivity.EXTRA_UI_WALLPAPER_FILE, cachedFile.getAbsolutePath());
                            }
                        } catch (IOException | RuntimeException ignored) {
                        }
                    }
                }
                int effectiveVariant = LockWallpaper.effectiveLockVariant(variant, currentPortraitVariant(), chibiEnabled);
                if (landscape) {
                    String[] assets = showPhone ? LockWallpaper.LANDSCAPE_IMAGES : LockWallpaper.LANDSCAPE_NO_PHONE;
                    intent.putExtra(LockArtworkActivity.EXTRA_UI_WALLPAPER_ASSET, assets[effectiveVariant]);
                } else {
                    if (showPhone) {
                        intent.putExtra(LockArtworkActivity.EXTRA_UI_WALLPAPER_ARCHIVE, LockWallpaper.archive().getPath());
                        intent.putExtra(LockArtworkActivity.EXTRA_UI_WALLPAPER_ENTRY, LockWallpaper.IMAGES[effectiveVariant]);
                    }
                    intent.putExtra(LockArtworkActivity.EXTRA_UI_WALLPAPER_ASSET, LockWallpaper.PORTRAIT_NO_PHONE[effectiveVariant]);
                }
            }
        } else {
            intent.putExtra(LockArtworkActivity.EXTRA_UI_CARD_COLOR, ui.surface);
            intent.putExtra(LockArtworkActivity.EXTRA_UI_BAR_COLOR, ui.background);
            intent.putExtra(LockArtworkActivity.EXTRA_UI_LIGHT_BARS, !ui.dark);
        }
        startActivity(intent);
    }

    private void navigate(int destination) {
        if (!customMenuEnabled && isFeatureScreen(destination)) {
            destination = 0;
        }
        if (activeDrawer != null) {
            activeDrawer.collapse();
        }
        if (destination != 1 && featuresSearchActive) {
            exitFeaturesSearch();
        }
        if (destination == ICON_PAGE) featureParent = 1;
        screen = destination;
        for (int i = 0; i < screens.size(); i++) {
            View page = screens.get(i);
            page.setVisibility(i == screen ? View.VISIBLE : View.GONE);
            if (page instanceof ScrollView scroll) {
                scroll.setClipToPadding(false);
                scroll.setPadding(0, 0, 0, dp(i < 3 ? 112 : 20) + navBarInset);
            }
        }
        if (featuresScroll != null) {
            featuresScroll.setClipToPadding(false);
            featuresScroll.setPadding(0, 0, 0, dp(112) + navBarInset);
        }
        if (screen == RUNTIME_LOGS_PAGE && currentLogText.isEmpty() && !loadingLogs) {
            refreshRuntimeLogs();
        }
        if (screen == ICON_CUSTOM_STYLE_PAGE) {
            onEnterIconCustomStylePage();
        }
        title.setMaxLines(screen == SYSTEM_LOCK_STYLES_PAGE ? 1 : Integer.MAX_VALUE);
        title.setEllipsize(screen == SYSTEM_LOCK_STYLES_PAGE ? TextUtils.TruncateAt.END : null);
        if (screen == SYSTEM_LOCK_STYLES_PAGE) {
            title.setText(themePickerTitle());
        } else if (screen == 0) {
            title.setText(getString(R.string.app_name));
        } else {
            title.setText(PAGE_TITLES[screen]);
        }
        title.setTextSize(screen == 0 ? 28 : screen < 3 ? 28 : 20);
        if (screen == 0) {
            ui.icon(title, R.mipmap.ic_launcher, 34, null, false);
        } else {
            title.setCompoundDrawablesRelative(null, null, null, null);
        }
        back.setVisibility(screen >= 3 ? View.VISIBLE : View.GONE);
        navigation.setVisibility(screen >= 3 ? View.GONE : View.VISIBLE);
        invalidateDock();
        refreshTabVisuals();
        syncMaterialLightPreviewState();
    }

    private void refreshTabVisuals() {
        for (int i = 0; i < tabs.size(); i++) {
            TabHolder holder = tabs.get(i);
            boolean active = i == screen;
            holder.container.setSelected(active);
            if (active) {
                GradientDrawable pill = new GradientDrawable();
                int fill = ui.dark
                        ? ((ui.selection & 0x00ffffff) | 0x88000000)
                        : ((ui.selection & 0x00ffffff) | 0xb8000000);
                pill.setColor(fill);
                pill.setCornerRadius(dp(22));
                pill.setStroke(Math.max(1, Math.round(ui.dpF(0.8f))), ui.dark ? 0x33ffffff : 0x66ffffff);
                holder.container.setBackground(pill);
            } else {
                holder.container.setBackground(null);
            }
            holder.icon.setImageTintList(ColorStateList.valueOf(active ? ui.accent : ui.secondary));
            holder.label.setTextColor(active ? ui.accent : ui.secondary);
            holder.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }
        if (navigation != null) {
            navigation.invalidate();
        }
    }

    private int resolveThemeColor() {
        if (appearance == null) {
            return RenderOptions.DEFAULT_COLOR;
        }
        int follow = ThemePreferences.readLockFollow(this);
        int palette = appearance.effectiveMode(-1, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        if (palette == RenderOptions.CUSTOM) {
            return appearance.color();
        }
        if (palette == RenderOptions.LOCK) {
            int variant = currentWallpaperVariant();
            if (variant == 3) {
                boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(this);
                boolean chibiFollow = chibiEnabled && ThemePreferences.readChibiWallpaperFollow(this);
                int pVar = currentPortraitVariant();
                if (!chibiEnabled || (chibiFollow && (pVar == 1 || pVar == 2))) {
                    variant = pVar;
                }
            }
            return LockWallpaper.clothesColor(variant, ui.dark);
        }
        return RenderOptions.DEFAULT_COLOR;
    }

    private int readUiThemeMode() {
        return preferences.getInt(PREF_UI_THEME_MODE, UI_THEME_DEFAULT);
    }

    private int readUiCustomColor() {
        return preferences.getInt(PREF_UI_THEME_COLOR, resolveThemeColor());
    }

    private void applyUiThemeMode() {
        int mode = readUiThemeMode();
        if (mode == UI_THEME_DEFAULT) {
            ui.setMonochromeTheme();
        } else if (mode == UI_THEME_CUSTOM) {
            ui.setThemeColor(readUiCustomColor());
        } else {
            ui.setThemeColor(resolveThemeColor());
        }
    }

    private void updateUiThemeLabel() {
        if (uiThemeValue == null) {
            return;
        }
        int mode = readUiThemeMode();
        if (mode == UI_THEME_CUSTOM) {
            uiThemeValue.setText(UI_THEME_CHOICES[mode] + " " + ThemeColorPicker.label(readUiCustomColor()));
        } else {
            uiThemeValue.setText(UI_THEME_CHOICES[mode]);
        }
    }

    private void chooseUiTheme(View anchor) {
        ui.showChoicePopup(anchor, UI_THEME_CHOICES, readUiThemeMode(), null, which -> {
            if (which == UI_THEME_CUSTOM) {
                ThemeColorPicker.show(this, readUiCustomColor(), picked -> {
                    preferences.edit()
                            .putInt(PREF_UI_THEME_MODE, UI_THEME_CUSTOM)
                            .putInt(PREF_UI_THEME_COLOR, picked)
                            .apply();
                    applyThemeColors();
                });
            } else {
                preferences.edit().putInt(PREF_UI_THEME_MODE, which).apply();
                applyThemeColors();
            }
        });
    }

    private int readUiBgMode() {
        int mode = preferences.getInt(PREF_UI_BG_MODE, SurfaceOptions.DEFAULT);
        return Math.max(SurfaceOptions.DEFAULT, Math.min(SurfaceOptions.LOCK, mode));
    }

    private void updateUiBgLabel() {
        if (uiBgValue != null) {
            uiBgValue.setText(UI_BG_CHOICES[readUiBgMode()]);
        }
    }

    private void chooseUiBackground(View anchor) {
        ui.showChoicePopup(anchor, UI_BG_CHOICES, readUiBgMode(), null, which -> {
            preferences.edit().putInt(PREF_UI_BG_MODE, which).apply();
            applyUiBackground();
            refreshSearchHistory();
        });
    }

    private void applyEdgeToEdgeInsets() {
        if (toolbarHeader != null) {
            toolbarHeader.setPadding(dp(16), dp(10) + statusBarInset, dp(16), dp(8));
        }
        if (navigation != null && navigation.getLayoutParams() instanceof FrameLayout.LayoutParams dockLp) {
            int targetBottom = dp(14) + navBarInset;
            if (dockLp.bottomMargin != targetBottom) {
                dockLp.bottomMargin = targetBottom;
                navigation.setLayoutParams(dockLp);
            }
        }
        for (int i = 0; i < screens.size(); i++) {
            View page = screens.get(i);
            if (page instanceof ScrollView scroll) {
                scroll.setClipToPadding(false);
                scroll.setPadding(0, 0, 0, dp(i < 3 ? 112 : 20) + navBarInset);
            }
        }
        if (featuresScroll != null) {
            featuresScroll.setClipToPadding(false);
            featuresScroll.setPadding(0, 0, 0, dp(112) + navBarInset);
        }
        if (logsPageRoot != null) {
            logsPageRoot.setPadding(0, 0, 0, navBarInset);
        }
        if (systemLockStylesPageRoot != null) {
            systemLockStylesPageRoot.setPadding(0, 0, 0, navBarInset);
        }
        if (iconCustomStylePageRoot != null) {
            iconCustomStylePageRoot.setPadding(dp(16), dp(4), dp(16), dp(12) + navBarInset);
        }
    }

    private static float sampleEffectiveWallpaperLuminance(
            Bitmap bmp, ColorMatrix matrix, int scrimColor, boolean topStrip) {
        if (bmp == null || bmp.isRecycled() || bmp.getWidth() <= 0 || bmp.getHeight() <= 0) {
            return 0f;
        }
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int yStart = topStrip ? 0 : Math.max(0, Math.round(h * 0.90f));
        int yEnd = topStrip ? Math.max(1, Math.round(h * 0.09f)) : h;
        int stepX = Math.max(1, w / 24);
        int stepY = Math.max(1, (yEnd - yStart) / 6);
        float[] m = matrix != null ? matrix.getArray() : null;
        float scrimA = Color.alpha(scrimColor) / 255f;
        float invScrimA = 1f - scrimA;
        float scrimR = Color.red(scrimColor);
        float scrimG = Color.green(scrimColor);
        float scrimB = Color.blue(scrimColor);
        double totalLuma = 0d;
        int count = 0;
        for (int y = yStart; y < yEnd; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                int px = bmp.getPixel(x, y);
                float r = Color.red(px);
                float g = Color.green(px);
                float b = Color.blue(px);
                if (m != null && m.length >= 20) {
                    float nr = m[0] * r + m[1] * g + m[2] * b + m[4];
                    float ng = m[5] * r + m[6] * g + m[7] * b + m[9];
                    float nb = m[10] * r + m[11] * g + m[12] * b + m[14];
                    r = Math.max(0f, Math.min(255f, nr));
                    g = Math.max(0f, Math.min(255f, ng));
                    b = Math.max(0f, Math.min(255f, nb));
                }
                float fr = r * invScrimA + scrimR * scrimA;
                float fg = g * invScrimA + scrimG * scrimA;
                float fb = b * invScrimA + scrimB * scrimA;
                totalLuma += Color.luminance(Color.rgb(
                        Math.round(Math.max(0f, Math.min(255f, fr))),
                        Math.round(Math.max(0f, Math.min(255f, fg))),
                        Math.round(Math.max(0f, Math.min(255f, fb)))));
                count++;
            }
        }
        return count > 0 ? (float) (totalLuma / count) : 0f;
    }

    private void applyUiBackground() {
        updateUiBgLabel();
        invalidateDock();
        if (rootContainer == null || uiWallpaperLayer == null || uiScrimLayer == null) {
            return;
        }
        int mode = readUiBgMode();
        int base = readUiThemeMode() == UI_THEME_CUSTOM ? readUiCustomColor() : resolveThemeColor();
        if (mode == SurfaceOptions.DEFAULT) {
            uiWallpaperLayer.setVisibility(View.GONE);
            uiWallpaperLayer.setRenderEffect(null);
            uiWallpaperLayer.clearColorFilter();
            uiScrimLayer.setVisibility(View.GONE);
            rootContainer.setBackgroundColor(ui.background);
            ui.styleCards(ui.surface);
            if (title != null) {
                title.setTextColor(ui.primary);
            }
            updateAboutHeroColors(ui.primary, ui.secondary);
            if (themePresetPreview != null) {
                themePresetPreview.invalidate();
            }
            if (back != null) {
                back.setBackground(ui.shape(ui.surface, 20));
            }
            ui.styleEdgeToEdgeBars(!ui.dark, !ui.dark);
            return;
        }
        if (mode == SurfaceOptions.COLOR
                || (mode == SurfaceOptions.LOCK
                && ThemePreferences.readDesktopBgMode(this) == SurfaceOptions.COLOR)) {
            uiWallpaperLayer.setVisibility(View.GONE);
            uiWallpaperLayer.setRenderEffect(null);
            uiWallpaperLayer.clearColorFilter();
            uiScrimLayer.setVisibility(View.GONE);
            int solid = LockWallpaper.resolvePageColor(base, ui.dark);
            rootContainer.setBackgroundColor(solid);
            int cardSurface = ui.dark ? 0xe0212331 : 0xecffffff;
            ui.styleCards(cardSurface);
            if (back != null) {
                back.setBackground(ui.shape(cardSurface, 20));
            }
            if (navigation != null) {
                navigation.invalidate();
            }
            boolean lightBars = Color.luminance(solid) > 0.45f;
            if (title != null) {
                title.setTextColor(lightBars ? 0xff191c2e : Color.WHITE);
            }
            updateAboutHeroColors(lightBars ? 0xff191c2e : Color.WHITE,
                    lightBars ? 0xff5a6073 : 0xd8eef0ff);
            if (themePresetPreview != null) {
                themePresetPreview.invalidate();
            }
            ui.styleEdgeToEdgeBars(lightBars, lightBars);
            return;
        }
        Bitmap wallpaper = loadUiBackgroundWallpaper();
        SurfaceOptions.BackgroundParams params = surfaces != null
                ? surfaces.params() : SurfaceOptions.BackgroundParams.STANDARD;
        int scrimColor = ui.dark ? 0x6614151e : 0x44f4f5f9;
        boolean lightStatusBars = !ui.dark;
        boolean lightNavBars = !ui.dark;
        if (wallpaper != null && !wallpaper.isRecycled()) {
            ColorMatrix cm = LockWallpaper.buildColorMatrix(
                    params.brightness(), params.contrast(), params.saturation(), 255);
            uiWallpaperLayer.setImageBitmap(wallpaper);
            uiWallpaperLayer.setColorFilter(new ColorMatrixColorFilter(cm));
            float blurRadius = ui.dpF(LockWallpaper.MAX_LAYER_BLUR_DP * params.layerBlur() / 100f);
            uiWallpaperLayer.setRenderEffect(blurRadius > 0.5f
                    ? RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP) : null);
            uiWallpaperLayer.setVisibility(View.VISIBLE);
            uiScrimLayer.setBackgroundColor(scrimColor);
            uiScrimLayer.setVisibility(View.VISIBLE);
            lightStatusBars = sampleEffectiveWallpaperLuminance(wallpaper, cm, scrimColor, true) > 0.48f;
            lightNavBars = sampleEffectiveWallpaperLuminance(wallpaper, cm, scrimColor, false) > 0.48f;
        } else {
            uiWallpaperLayer.setVisibility(View.GONE);
            uiScrimLayer.setVisibility(View.GONE);
            rootContainer.setBackgroundColor(ui.background);
        }
        int cardSurface = ui.dark ? 0xd4212331 : 0xe0ffffff;
        ui.styleCards(cardSurface);
        if (back != null) {
            back.setBackground(ui.shape(cardSurface, 20));
        }
        if (navigation != null) {
            navigation.invalidate();
        }
        if (title != null) {
            title.setTextColor(lightStatusBars ? 0xff191c2e : Color.WHITE);
        }
        updateAboutHeroColors(lightStatusBars ? 0xff191c2e : Color.WHITE,
                lightStatusBars ? 0xff5a6073 : 0xd8eef0ff);
        if (themePresetPreview != null) {
            themePresetPreview.invalidate();
        }
        ui.styleEdgeToEdgeBars(lightStatusBars, lightNavBars);
    }

    private void applyThemeColors() {
        applyUiThemeMode();
        updateUiThemeLabel();
        applyUiBackground();
        refreshTabVisuals();
        for (TextView heading : sectionHeadings) {
            heading.setTextColor(ui.accent);
        }
        for (TextView collapseBtn : drawerCollapseButtons) {
            collapseBtn.setTextColor(ui.accent);
        }
        recolorBadge(activationBadge, ui.selection, ui.accent, 12);
        if (themeLockButton != null) {
            themeLockButton.restyle(ui.accent, ui.secondary);
        }
        if (themeLockDivider != null) {
            themeLockDivider.setBackgroundColor(ui.divider);
        }
        if (themePresetPill != null) {
            themePresetPill.restyle();
        }
        if (themePresetPreview != null) {
            themePresetPreview.invalidate();
        }
        updateThemePresetBadge(activeThemePreset);
        for (FrameLayout badge : monochromeBadges) {
            recolorBadge(badge, ui.selection, ui.accent, 10);
        }
        for (Switch toggle : styledSwitches) {
            ui.styleSwitchColors(toggle);
        }
        for (SeekBar slider : styledSliders) {
            ui.styleSliderColors(slider);
        }
        for (ExpandableMultiSelect drawer : drawers) {
            drawer.restyle();
        }
        int accentOnText = Color.luminance(ui.accent) > 0.72f ? 0xff191c2e : Color.WHITE;
        if (refreshLogsButton != null) {
            refreshLogsButton.setBackground(ui.shape(ui.selection, 12));
            refreshLogsButton.setTextColor(ui.accent);
        }
        if (clearLogsButton != null) {
            clearLogsButton.setBackground(ui.shape(ui.selection, 12));
            clearLogsButton.setTextColor(ui.accent);
        }
        if (saveLogsButton != null) {
            saveLogsButton.setBackground(ui.shape(ui.selection, 14));
            saveLogsButton.setTextColor(ui.accent);
        }
        if (shareLogsButton != null) {
            shareLogsButton.setBackground(ui.shape(ui.accent, 14));
            shareLogsButton.setTextColor(accentOnText);
        }
        if (unactivatedGuideDivider != null) {
            unactivatedGuideDivider.setBackgroundColor(ui.divider);
        }
        if (unactivatedGuideText != null) {
            unactivatedGuideText.setTextColor(ui.secondary);
        }
        if (unactivatedRestartButton != null) {
            unactivatedRestartButton.setBackground(ui.shape(ui.accent, 12));
            unactivatedRestartButton.setTextColor(accentOnText);
        }
        if (unactivatedReprobeButton != null) {
            unactivatedReprobeButton.setBackground(ui.shape(ui.selection, 12));
            unactivatedReprobeButton.setTextColor(ui.accent);
        }
        updateSystemLockStyleActionButtons();
        updateSystemLockStyleCardsUi();
        refreshSearchHistory();
        if (featuresSearchCard != null) {
            GradientDrawable searchBg = new GradientDrawable();
            searchBg.setColor(currentCardSurfaceColor());
            searchBg.setCornerRadius(dp(23));
            searchBg.setStroke(Math.max(1, Math.round(ui.dpF(0.8f))),
                    ui.dark ? 0x28ffffff : 0x18000000);
            featuresSearchCard.setBackground(searchBg);
        }
        if (featuresSearchIcon != null) {
            featuresSearchIcon.setImageTintList(ColorStateList.valueOf(ui.secondary));
        }
        if (featuresSearchInput != null) {
            featuresSearchInput.setTextColor(ui.primary);
            featuresSearchInput.setHintTextColor(ui.secondary);
            String q = featuresSearchInput.getText() == null ? "" : featuresSearchInput.getText().toString();
            if (!q.trim().isEmpty()) {
                filterFeaturesSearch(q);
            }
        }
        if (featuresSearchClear != null) {
            featuresSearchClear.setTextColor(ui.secondary);
        }
        if (featuresSearchCancel != null) {
            featuresSearchCancel.setTextColor(ui.accent);
        }
        if (featuresSearchActive) {
            refreshSearchHistory();
        }
    }

    private void recolorBadge(FrameLayout badge, int bgColor, int iconColor, int radiusDp) {
        if (badge == null) {
            return;
        }
        if (badge.getBackground() instanceof GradientDrawable shape) {
            shape.setColor(bgColor);
        } else {
            badge.setBackground(ui.shape(bgColor, radiusDp));
        }
        if (badge.getChildCount() > 0 && badge.getChildAt(0) instanceof ImageView image) {
            image.setImageTintList(ColorStateList.valueOf(iconColor));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_WARM_STYLES) {
            StyleRequest request = warmingStyles;
            warmingStyles = null;
            if (request != null && request == currentStyleRequest) {
                if (resultCode == RESULT_OK) {
                    wallpaperReady = true;
                    sendStyleRequest(request, false);
                } else {
                    warmupFailed = true;
                    finishStyleRequest(request, false, "请检查 LSPosed 壁纸作用域并重启壁纸进程", null);
                }
            }
            return;
        }
        if (requestCode == REQUEST_EDIT_LOCK_STYLE) {
            if (resultCode == RESULT_OK) {
                reloadStylesOnNextResume = true;
            } else {
                Toast.makeText(this, "打开系统锁屏编辑页失败，请检查 LSPosed 壁纸作用域", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri uri = data.getData();
        if (uri == null && data.getClipData() != null && data.getClipData().getItemCount() > 0) {
            uri = data.getClipData().getItemAt(0).getUri();
        }
        if (uri == null) {
            return;
        }
        if (requestCode == REQUEST_SAVE_LOG) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    throw new IOException("无法打开目标文件");
                }
                out.write(currentLogText.getBytes(StandardCharsets.UTF_8));
                out.flush();
                RuntimeLogStore.logApp(this, "Logs", "Saved log file via SAF");
                Toast.makeText(this, "日志已保存", Toast.LENGTH_SHORT).show();
            } catch (IOException | SecurityException error) {
                RuntimeLogStore.logApp(this, "Logs", "Save failed: " + error.getMessage());
                Toast.makeText(this, "保存日志失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_EXPORT_CONFIG) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    throw new IOException("无法打开目标文件");
                }
                ConfigBackup.ConfigData current = ConfigBackup.readCurrent(
                        this, preferences, PREF_UI_THEME_MODE, PREF_UI_THEME_COLOR, PREF_UI_BG_MODE,
                        standaloneArtwork, startShortcut, endShortcut);
                String json = ConfigBackup.toJson(current, appVersion());
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.flush();
                RuntimeLogStore.logApp(this, "Config", "Exported config JSON");
                Toast.makeText(this, "配置已导出", Toast.LENGTH_SHORT).show();
            } catch (IOException | JSONException | SecurityException error) {
                RuntimeLogStore.logApp(this, "Config", "Export failed: " + error.getMessage());
                Toast.makeText(this, "导出配置失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_IMPORT_CONFIG) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    throw new IOException("无法读取所选文件");
                }
                byte[] bytes = in.readNBytes(256 * 1024 + 1);
                if (bytes.length > 256 * 1024) {
                    throw new IOException("配置文件过大");
                }
                ConfigBackup.ConfigData imported = ConfigBackup.fromJson(new String(bytes, StandardCharsets.UTF_8));
                RuntimeLogStore.logApp(this, "Config", "Imported config JSON");
                applyConfigBackup(imported, "已导入配置");
            } catch (IOException | JSONException | SecurityException error) {
                RuntimeLogStore.logApp(this, "Config", "Import failed: " + error.getMessage());
                Toast.makeText(this, "导入配置失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void addMoreActionRow(LinearLayout group, int iconRes, String label, String note,
            boolean withDivider, Runnable action) {
        if (withDivider) {
            group.addView(ui.divider(56));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        row.addView(monochromeBadge(iconRes));
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 16, ui.primary));
        if (note != null) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(rightIcon(R.drawable.settings_icon_chevron_right, 18));
        row.setOnClickListener(v -> action.run());
        group.addView(row);
        controls.add(row);
    }

    private void exportConfig() {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "notification-glass-config-" + stamp + ".json");
        try {
            startActivityForResult(intent, REQUEST_EXPORT_CONFIG);
        } catch (RuntimeException error) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void importConfig() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
        try {
            startActivityForResult(intent, REQUEST_IMPORT_CONFIG);
        } catch (RuntimeException error) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmResetDefaults() {
        new AlertDialog.Builder(this)
                .setTitle("恢复默认设置")
                .setMessage("将重置外观材质、通知、控制中心、锁屏、壁纸、图标、材质参数与模块配色为默认值，同时清空首页主题预设并收起底部「功能」菜单（保留当前模块总开关状态）。")
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复默认", (dialog, which) -> {
                    if (waiting) {
                        Toast.makeText(this, "正在应用上一次操作，请稍候", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean keepEnabled = ThemePreferences.readModule(this).enabled();
                    RuntimeLogStore.logApp(this, "Config", "Restoring default settings");
                    pendingResetDefaults = true;
                    applyConfigBackup(ConfigBackup.defaults(keepEnabled), "已恢复默认设置", true);
                })
                .show();
    }

    private void applyConfigBackup(ConfigBackup.ConfigData data, String successToast) {
        applyConfigBackup(data, successToast, false);
    }

    private void applyConfigBackup(ConfigBackup.ConfigData data, String successToast, boolean isResetDefaults) {
        if (waiting) {
            Toast.makeText(this, "正在应用上一次操作，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        ConfigBackup.FallbackResult sanitized = ConfigBackup.sanitizeMissingCustomWallpapers(this, data);
        ConfigBackup.ConfigData effective = sanitized.data();
        String finalToast = sanitized.anyFallback()
                ? successToast + "（部分自定义壁纸文件不存在，已自动回退默认背景）"
                : successToast;
        if (scopeModDrawer != null && scopeModDrawer.open) {
            scopeModDrawer.collapse();
        }
        pendingConfigToast = finalToast;
        pendingConfigData = effective;
        Intent intent = ConfigBackup.applyToIntent(controlIntent(), effective);
        if (isResetDefaults) {
            intent.putExtra(RESET_DEFAULTS, true);
        }
        sendControl(intent, "正在应用配置…");
    }

    private void commitLocalConfigPrefs(ConfigBackup.ConfigData effective, boolean isResetDefaults) {
        if (effective == null) {
            return;
        }
        SharedPreferences.Editor prefsEditor = preferences.edit()
                .putInt(PREF_UI_THEME_MODE, effective.uiThemeMode())
                .putInt(PREF_UI_THEME_COLOR, effective.uiThemeColor())
                .putInt(PREF_UI_BG_MODE, effective.uiBgMode())
                .putBoolean(QS_THEME, effective.qsTheme())
                .putBoolean(ONGOING_SNOWFLAKES, effective.ongoingSnowflakes())
                .putBoolean(NOTIFICATION_DARK_SOLID, effective.notificationDarkSolid())
                .putBoolean(DARK_THEME, effective.darkTheme());
        if (isResetDefaults) {
            prefsEditor.remove(SEARCH_HISTORY)
                    .putBoolean(PREF_CUSTOM_ICON_CHECKS_COLLAPSED, false);
            customIconChecksCollapsed = false;
            applyCustomIconChecksCollapsedState();
        }
        prefsEditor.apply();
        if (isResetDefaults) {
            refreshSearchHistory();
        }
        applyThemeColors();
        if (!standaloneArtwork) {
            SharedPreferences art = LockArtworkProvider.preferences(this);
            int flags = LockArtworkProvider.flags(art);
            int nextFlags = flags;
            nextFlags = effective.lockSignature()
                    ? (nextFlags | LockArtworkProvider.SIGNATURE)
                    : (nextFlags & ~LockArtworkProvider.SIGNATURE);
            nextFlags = effective.lockShowLogo()
                    ? (nextFlags | LockArtworkProvider.SHOW_LOGO)
                    : (nextFlags & ~LockArtworkProvider.SHOW_LOGO);
            nextFlags = effective.lockShowPhone()
                    ? (nextFlags | LockArtworkProvider.SHOW_PHONE)
                    : (nextFlags & ~LockArtworkProvider.SHOW_PHONE);
            if (isResetDefaults) {
                nextFlags &= ~(LockArtworkProvider.CUSTOM_PHONE | LockArtworkProvider.FLAT_PHONE_ART);
                deleteArtworkFile(LockArtworkProvider.artwork(this, LockArtworkProvider.LOGO));
                deleteArtworkFile(LockArtworkProvider.artwork(this, LockArtworkProvider.PHONE));
                deleteArtworkFile(LockArtworkProvider.artwork(this, LockArtworkProvider.FREE_IMAGE));
            }
            String currentLogo = LockArtworkProvider.activeLogo(art);
            String nextLogo = ConfigBackupPolicy.normalizeLockActiveLogo(
                    effective.lockActiveLogo(), LockArtworkProvider.BRANDS);
            boolean logoChanged = !nextLogo.equals(currentLogo);
            if (nextFlags != flags || logoChanged) {
                SharedPreferences.Editor editor = art.edit();
                if (nextFlags != flags) {
                    editor.putInt(LockArtworkProvider.DISPLAY_FLAGS, nextFlags);
                }
                if (logoChanged) {
                    editor.putString(LockArtworkProvider.ACTIVE_LOGO, nextLogo);
                }
                LockArtworkProvider.save(this, editor);
            }
        }
    }

    private static void deleteArtworkFile(File file) {
        if (file == null) {
            return;
        }
        try {
            if (file.exists()) {
                file.delete();
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void showResetDefaultsResultDialog(boolean needsRestart) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle("已恢复默认设置");
        if (needsRestart) {
            builder.setMessage("全部配置已还原为默认值，底部「功能」菜单已收起。检测到部分系统材质需重新加载，是否立即重启系统界面？")
                    .setNegativeButton("暂不", null)
                    .setPositiveButton("立即重启系统界面", (dialog, which) -> restartSystemUiScope());
        } else {
            builder.setMessage("全部配置已还原为默认值，首页主题预设已取消勾选并收起底部「功能」菜单。如需细调，可在首页切换至「自定义」展开；若仍有少数界面未即时刷新，可重启系统界面。")
                    .setNegativeButton("重启系统界面", (dialog, which) -> restartSystemUiScope())
                    .setPositiveButton("知道了", null);
        }
        builder.show();
    }

    private void restartSystemUiScope() {
        if (!moduleProbeActive) {
            restartScopesViaRoot(List.of(SYSTEM_UI), false);
            return;
        }
        Intent restart = new Intent(RESTART)
                .setPackage(SYSTEM_UI)
                .putExtra(RESTART_PACKAGES, new String[]{SYSTEM_UI});
        sendControl(restart, "正在重启系统界面…", null);
    }

    private LinearLayout buildRuntimeLogsPage() {
        LinearLayout page = ui.column();
        page.setPadding(dp(16), dp(4), dp(16), dp(16));

        LinearLayout header = ui.horizontal();
        header.setGravity(Gravity.CENTER_VERTICAL);
        logStatusView = ui.text("正在准备运行日志…", 12.5f, ui.secondary);
        logStatusView.setMaxLines(2);
        logStatusView.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(logStatusView, new LinearLayout.LayoutParams(0, -2, 1f));

        refreshLogsButton = actionChip("刷新", ui.selection, ui.accent, this::refreshRuntimeLogs);
        refreshLogsButton.setTextSize(12.5f);
        refreshLogsButton.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(-2, dp(32));
        refreshLp.setMarginStart(dp(8));
        header.addView(refreshLogsButton, refreshLp);

        clearLogsButton = actionChip("清空", ui.selection, ui.accent, this::clearRuntimeLogs);
        clearLogsButton.setTextSize(12.5f);
        clearLogsButton.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(-2, dp(32));
        clearLp.setMarginStart(dp(6));
        header.addView(clearLogsButton, clearLp);

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = dp(10);
        page.addView(header, headerLp);

        FrameLayout logCard = new FrameLayout(this);
        logCard.setBackground(ui.shape(ui.surface, 18));
        logCard.setElevation(dp(2));
        logScrollView = new ScrollView(this);
        logScrollView.setVerticalScrollBarEnabled(true);
        logScrollView.setClipToPadding(false);
        logScrollView.setPadding(dp(14), dp(12), dp(14), dp(12));
        logContentView = ui.text("正在抓取模块日志与系统 logcat…", 11.5f, ui.primary);
        logContentView.setTypeface(Typeface.MONOSPACE);
        logContentView.setTextIsSelectable(true);
        logContentView.setLineSpacing(ui.dpF(2), 1.0f);
        logScrollView.addView(logContentView, new FrameLayout.LayoutParams(-1, -2));
        logCard.addView(logScrollView, new FrameLayout.LayoutParams(-1, -1));
        page.addView(logCard, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout actions = ui.horizontal();
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(12);
        saveLogsButton = actionChip("保存日志", ui.selection, ui.accent, this::saveRuntimeLogs);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        saveLp.setMarginEnd(dp(10));
        actions.addView(saveLogsButton, saveLp);

        shareLogsButton = actionChip("分享日志", ui.accent, Color.WHITE, this::shareRuntimeLogs);
        actions.addView(shareLogsButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        page.addView(actions, actionsLp);
        return page;
    }

    private void refreshRuntimeLogs() {
        if (loadingLogs) {
            return;
        }
        loadingLogs = true;
        if (logStatusView != null) {
            logStatusView.setText("正在抓取运行日志与系统 logcat…");
        }
        String version = appVersion();
        final Context appContext = getApplicationContext();
        String fw = framework != null ? framework.getText().toString() : "";
        try {
        new Thread(() -> {
            RuntimeLogCollector.Snapshot collected = null;
            String errorMessage = null;
            try {
                collected = RuntimeLogCollector.collect(appContext, version, fw);
            } catch (Throwable error) {
                errorMessage = error.getMessage();
                RuntimeLogStore.logApp(appContext, "Logs", "Collect failed: " + errorMessage);
            }
            final RuntimeLogCollector.Snapshot snapshot = collected;
            final String failure = errorMessage;
            runOnUiThread(() -> {
                loadingLogs = false;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (snapshot == null) {
                    if (logStatusView != null) {
                        logStatusView.setText("读取运行日志失败");
                    }
                    Toast.makeText(this, "读取运行日志失败" + (failure != null && !failure.isEmpty() ? "：" + failure : ""),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                currentLogText = snapshot.text();
                if (logStatusView != null) {
                    logStatusView.setText(snapshot.summary());
                }
                if (logContentView != null) {
                    logContentView.setText(currentLogText.isEmpty() ? "暂无日志内容" : currentLogText);
                }
                if (logScrollView != null) {
                    logScrollView.post(() -> logScrollView.fullScroll(View.FOCUS_DOWN));
                }
            });
        }, "NotificationGlass runtime logs").start();
        } catch (Throwable error) {
            loadingLogs = false;
            if (logStatusView != null) {
                logStatusView.setText("读取运行日志失败");
            }
            Toast.makeText(this, "读取运行日志失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void clearRuntimeLogs() {
        if (loadingLogs) {
            return;
        }
        loadingLogs = true;
        if (logStatusView != null) {
            logStatusView.setText("正在清空模块运行日志…");
        }
        try {
            new Thread(() -> {
                boolean ok = false;
                try {
                    RuntimeLogCollector.clearLogs(getApplicationContext());
                    ok = true;
                } catch (Throwable error) {
                    RuntimeLogStore.logApp(getApplicationContext(), "Logs", "Clear failed: " + error.getMessage());
                }
                final boolean cleared = ok;
                runOnUiThread(() -> {
                    loadingLogs = false;
                    if (!isFinishing() && !isDestroyed()) {
                        if (!cleared) {
                            Toast.makeText(this, "清空模块运行日志失败", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Toast.makeText(this, "模块运行日志已清空", Toast.LENGTH_SHORT).show();
                        refreshRuntimeLogs();
                    }
                });
            }, "NotificationGlass clear logs").start();
        } catch (Throwable error) {
            loadingLogs = false;
            Toast.makeText(this, "清空模块运行日志失败", Toast.LENGTH_SHORT).show();
        }
    }

    private String logFileName() {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        return "notification-glass-log-" + stamp + ".txt";
    }

    private void saveRuntimeLogs() {
        if (currentLogText == null || currentLogText.isBlank()) {
            Toast.makeText(this, "暂无可保存的日志", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, logFileName());
        try {
            startActivityForResult(intent, REQUEST_SAVE_LOG);
        } catch (RuntimeException error) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareRuntimeLogs() {
        if (sharingLogs) {
            return;
        }
        if (currentLogText == null || currentLogText.isBlank()) {
            Toast.makeText(this, "暂无可分享的日志", Toast.LENGTH_SHORT).show();
            return;
        }
        sharingLogs = true;
        final Context appContext = getApplicationContext();
        final String name = logFileName();
        final String logText = currentLogText;
        try {
            new Thread(() -> {
                Uri uri = null;
                Throwable shareError = null;
                try {
                    uri = RuntimeLogProvider.writeShareFile(appContext, name, logText);
                    RuntimeLogStore.logApp(appContext, "Logs", "Shared log file: " + name);
                } catch (IOException | RuntimeException error) {
                    shareError = error;
                    RuntimeLogStore.logApp(appContext, "Logs", "Share failed: " + error.getMessage());
                }
                final Uri shareUri = uri;
                final Throwable failure = shareError;
                runOnUiThread(() -> {
                    sharingLogs = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (failure != null || shareUri == null) {
                        Toast.makeText(this, "分享日志失败：" + (failure != null ? failure.getMessage() : ""),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_STREAM, shareUri);
                        send.putExtra(Intent.EXTRA_SUBJECT, name);
                        send.setClipData(ClipData.newRawUri(name, shareUri));
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send, "分享运行日志"));
                    } catch (RuntimeException launchError) {
                        RuntimeLogStore.logApp(appContext, "Logs", "Share failed: " + launchError.getMessage());
                        Toast.makeText(this, "分享日志失败：" + launchError.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            }, "NotificationGlass share logs").start();
        } catch (Throwable error) {
            sharingLogs = false;
            Toast.makeText(this, "分享日志失败：" + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("screen", screen);
        state.putInt("feature_parent", featureParent);
        state.putInt("theme_picker_mode", themePickerMode);
        state.putInt("theme_picker_parent", themePickerParent);
        state.putInt("theme_picker_selection", selectedSystemLockStyleId);
    }

    @Override
    public void onBackPressed() {
        if (screen == 1 && featuresSearchActive) {
            exitFeaturesSearch();
            return;
        }
        if (screen == BACKGROUND_PARAMS_PAGE) {
            navigate(WALLPAPER_PAGE);
        } else if (screen == MATERIAL_GLASS_PAGE || screen == MATERIAL_SOLID_PAGE
                || screen == MATERIAL_GRADIENT_PAGE) {
            navigate(MATERIAL_PARAMS_PAGE);
        } else if (screen == ICON_CUSTOM_STYLE_PAGE) {
            hideSoftKeyboard(customIconSearchInput);
            flushCustomIconStyleSave();
            navigate(ICON_PAGE);
        } else if (screen == SYSTEM_LOCK_STYLES_PAGE) {
            if (applyingSystemLockStyle) {
                Toast.makeText(this, "正在应用，请稍候", Toast.LENGTH_SHORT).show();
                return;
            }
            navigate(themePickerParent);
        } else if (screen == DEVICE_INFO_PAGE) {
            navigate(0);
        } else if (screen == ABOUT_PAGE) {
            navigate(2);
        } else if (screen >= 3) {
            navigate(featureParent);
        } else if (screen != 0) {
            navigate(0);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        lockArtworkPackages = LockArtworkOwner.watchStandalone(this, installed -> {
            standaloneArtwork = installed;
            updateControlAvailability();
        });
    }

    @Override
    protected void onStop() {
        flushCustomIconStyleSave();
        if (lockArtworkPackages != null) {
            unregisterReceiver(lockArtworkPackages);
            lockArtworkPackages = null;
        }
        super.onStop();
    }

    private void registerSystemAodObserver() {
        if (systemAodObserver != null) {
            return;
        }
        ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                if (!isFinishing() && !isDestroyed()) {
                    updateControlAvailability();
                }
            }
        };
        try {
            for (Uri uri : new Uri[]{
                    ThemePreferences.systemAodSwitchUri(),
                    ThemePreferences.systemAodEnableUri(),
                    ThemePreferences.systemDozeEnabledUri()}) {
                if (uri != null) {
                    getContentResolver().registerContentObserver(uri, false, observer);
                }
            }
            systemAodObserver = observer;
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        if (featuresTabAnimator != null) {
            featuresTabAnimator.cancel();
            featuresTabAnimator = null;
        }
        if (systemAodObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(systemAodObserver);
            } catch (RuntimeException ignored) {
            }
            systemAodObserver = null;
        }
        if (staleScopeDialog != null && staleScopeDialog.isShowing()) {
            staleScopeDialog.dismiss();
        }
        staleScopeDialog = null;
        if (invalidScopeDialog != null && invalidScopeDialog.isShowing()) {
            invalidScopeDialog.dismiss();
        }
        invalidScopeDialog = null;
        if (phoneFirstRebootDialog != null && phoneFirstRebootDialog.isShowing()) {
            phoneFirstRebootDialog.dismiss();
        }
        phoneFirstRebootDialog = null;
        cancelPendingReprobes();
        materialLightResumed = false;
        if (materialPreviewCanvas != null) {
            GlassDynamicLight.setPreviewHost(materialPreviewCanvas, false);
        }
        if (materialGlassPreviewCanvas != null) {
            GlassDynamicLight.setPreviewHost(materialGlassPreviewCanvas, false);
        }
        GlassDynamicLight.setPaused(true);
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        stylesResumed = false;
        materialLightResumed = false;
        syncMaterialLightPreviewState();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        stylesResumed = true;
        updateThemeLockUi(false);
        IconPackDetector.invalidateCache();
        IconPackPolicy.Profile resumedPack = GlobalIconStyle.currentIconPackProfile(this);
        boolean iconPackChanged = !resumedPack.fingerprint.equals(lastResumedIconPackFingerprint);
        lastResumedIconPackFingerprint = resumedPack.fingerprint;
        if (iconPackChanged) {
            customIconAppsLoaded = false;
            rowIcons.evictAll();
            if (iconPreview != null) {
                iconPreview.update(null);
            }
            if (screen == ICON_CUSTOM_STYLE_PAGE) {
                if (!resumedPack.supportsThirdPartyMatte()) {
                    hideSoftKeyboard(customIconSearchInput);
                    flushCustomIconStyleSave();
                    navigate(ICON_PAGE);
                } else {
                    if (!customIconAppsLoading || !resumedPack.fingerprint.equals(customIconLoadingFingerprint)) {
                        loadCustomIconAppsAsync();
                    }
                }
            }
        }
        materialLightResumed = true;
        syncMaterialLightPreviewState();
        if (reloadStylesOnNextResume && screen == SYSTEM_LOCK_STYLES_PAGE) {
            reloadStylesOnNextResume = false;
            loadSystemLockStyles();
        } else {
            pumpStyleRequests();
        }
        customThemeActive = ThemePreferences.isCustomThemeApplied();
        updateControlAvailability();
        if (!waiting) {
            sendControl(controlIntent().putExtra(SHORTCUT_QUERY, true), "正在读取模块状态…");
        }
        probePhoneInjection();
    }

    private int dp(int value) {
        return ui.dp(value);
    }

    private TextView section(LinearLayout content, String label) {
        TextView heading = ui.heading(label);
        sectionHeadings.add(heading);
        content.addView(heading);
        return heading;
    }

    private LinearLayout addEmptyStateCard(LinearLayout page, String message) {
        LinearLayout card = ui.group(page);
        TextView text = ui.text(message, 14f, ui.secondary);
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(16), dp(22), dp(16), dp(22));
        card.addView(text, new LinearLayout.LayoutParams(-1, -2));
        card.setVisibility(View.GONE);
        return card;
    }

    private static int choiceIndex(int[] values, int target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) {
                return i;
            }
        }
        return 0;
    }

    private void chooseSurface(View anchor, boolean card, int scope) {
        String[] modes = card ? CARD_CHOICES : BACKGROUND_CHOICES;
        String[] items;
        if (scope < 0) {
            items = modes;
        } else {
            items = new String[modes.length + 1];
            items[0] = "跟随全局";
            System.arraycopy(modes, 0, items, 1, modes.length);
        }
        SurfaceOptions.Choice saved = scope < 0 ? null : surfaces.scopes().get(scope);
        int current;
        if (scope < 0) {
            current = card ? choiceIndex(CARD_VALUES, surfaces.cards()) : surfaces.background();
        } else if (card) {
            current = saved.cards() == SurfaceOptions.INHERIT ? 0 : choiceIndex(CARD_VALUES, saved.cards()) + 1;
        } else {
            current = saved.background() + 1;
        }
        ui.showChoicePopup(anchor, items, current, null, position -> {
            int mode;
            if (scope < 0) {
                mode = card ? CARD_VALUES[position] : position;
            } else if (position == 0) {
                mode = SurfaceOptions.INHERIT;
            } else {
                mode = card ? CARD_VALUES[position - 1] : position - 1;
            }
            requestSurfaces(surfaces.withMode(card, scope, mode));
        });
    }

    private void backgroundParamsControls(LinearLayout page) {
        bgPreviewSectionHeading = section(page, "实时效果预览");
        LinearLayout previewCard = ui.group(page);
        bgPreviewCard = previewCard;
        previewCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        bgGeneralPreviewBox = buildGeneralPreview();
        previewCard.addView(bgGeneralPreviewBox, previewLayoutParams(118));
        bgShadePreviewBox = buildShadePreview();
        previewCard.addView(bgShadePreviewBox, previewLayoutParams(132));
        bgPreviewNote = ui.text("透明度和背景模糊作用于通知、控制中心、电源与全局音量界面；通用调整作用于全部启用页面。", 12.5f, ui.secondary);
        previewCard.addView(bgPreviewNote);

        bgParamsSectionHeading = section(page, "背景参数调节");
        LinearLayout drawerCard = ui.group(page);
        bgDrawerCard = drawerCard;
        cardGroups.add(drawerCard);

        LinearLayout generalContent = ui.column();
        generalContent.setPadding(dp(12), dp(10), dp(12), dp(6));
        LinearLayout generalRow1 = sliderRow(generalContent);
        layerBlurSlider = backgroundSlider(generalRow1, "图层模糊", 100, "%", false);
        brightnessSlider = backgroundSlider(generalRow1, "亮度", 200, "%", true);
        LinearLayout generalRow2 = sliderRow(generalContent);
        contrastSlider = backgroundSlider(generalRow2, "对比度", 200, "%", false);
        saturationSlider = backgroundSlider(generalRow2, "饱和度", 200, "%", true);

        LinearLayout shadeContent = ui.column();
        shadeContent.setPadding(dp(12), dp(10), dp(12), dp(6));
        LinearLayout shadeRow = sliderRow(shadeContent);
        transparencySlider = backgroundSlider(shadeRow, "透明度", 100, "%", false);
        backdropBlurSlider = backgroundSlider(shadeRow, "背景模糊", 100, "%", true);
        bgBackdropBlurHint = ui.text("需先调高「透明度」（> 0%）透出底层画面，方可调节背景模糊", 12f, ui.secondary);
        LinearLayout.LayoutParams blurHintLp = new LinearLayout.LayoutParams(-1, -2);
        blurHintLp.topMargin = dp(2);
        blurHintLp.bottomMargin = dp(4);
        shadeContent.addView(bgBackdropBlurHint, blurHintLp);

        addBackgroundDrawer(drawerCard, "通用调整", "图层模糊、亮度、对比度与饱和度",
                false, true, generalContent, () -> {
                    SurfaceOptions.BackgroundParams std = SurfaceOptions.BackgroundParams.STANDARD;
                    loadBackgroundSliders(new SurfaceOptions.BackgroundParams(
                            transparencySlider.getProgress(),
                            std.layerBlur(),
                            backdropBlurSlider.getProgress(),
                            std.brightness(),
                            std.contrast(),
                            std.saturation(),
                            surfaces.params().blurRadius()));
                    saveBackgroundParams();
                });
        addBackgroundDrawer(drawerCard, "通知与系统浮层调整", "透明度与背景模糊（控制中心、电源、全局音量）",
                true, false, shadeContent, () -> {
                    SurfaceOptions.BackgroundParams std = SurfaceOptions.BackgroundParams.STANDARD;
                    loadBackgroundSliders(new SurfaceOptions.BackgroundParams(
                            std.transparency(),
                            layerBlurSlider.getProgress(),
                            std.backdropBlur(),
                            brightnessSlider.getProgress(),
                            contrastSlider.getProgress(),
                            saturationSlider.getProgress(),
                            surfaces.params().blurRadius()));
                    saveBackgroundParams();
                });
        bgParamsEmptyCard = addEmptyStateCard(page, "当前页面背景均为「保持原样」或模块未生效，暂无可调节的背景参数");

        loadBackgroundSliders(surfaces.params());
    }

    private void addBackgroundDrawer(LinearLayout card, String label, String note, boolean withDivider,
            boolean isGeneral, View content, Runnable onResetSection) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        TextView noteView = null;
        if (note != null) {
            noteView = secondaryNote(note);
            texts.addView(noteView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("标准", 13.5f, ui.secondary);
        value.setSingleLine(true);
        value.setEllipsize(TextUtils.TruncateAt.END);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(-2, -2);
        valLp.setMarginStart(dp(6));
        row.addView(value, valLp);

        FrameLayout endSlot = new FrameLayout(this);
        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(-2, -2);
        endLp.setMarginStart(dp(6));
        row.addView(endSlot, endLp);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.settings_icon_chevron_right);
        arrow.setImageTintList(ColorStateList.valueOf(ui.secondary));
        arrow.setRotation(90f);
        endSlot.addView(arrow, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        wrapper.addView(row);

        LinearLayout drawer = ui.column();
        drawer.setVisibility(View.GONE);
        drawer.setPadding(dp(4), 0, dp(4), dp(4));
        drawer.addView(ui.divider(10));
        drawer.addView(content, new LinearLayout.LayoutParams(-1, -2));
        drawer.addView(ui.divider(10));

        LinearLayout drawerActions = ui.horizontal();
        drawerActions.setPadding(0, dp(4), 0, dp(2));
        TextView resetBtn = ui.text("恢复默认", 14, ui.secondary);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setMinHeight(dp(40));
        resetBtn.setBackground(ui.ripple(12));
        resetBtn.setOnClickListener(v -> onResetSection.run());
        drawerActions.addView(resetBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        controls.add(resetBtn);

        TextView collapseBtn = ui.text("收起", 14, ui.accent);
        collapseBtn.setTypeface(null, Typeface.BOLD);
        collapseBtn.setGravity(Gravity.CENTER);
        collapseBtn.setMinHeight(dp(40));
        collapseBtn.setBackground(ui.ripple(12));
        collapseBtn.setOnClickListener(v -> toggleBackgroundDrawer(isGeneral, wrapper));
        drawerActions.addView(collapseBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        drawerCollapseButtons.add(collapseBtn);
        drawer.addView(drawerActions, new LinearLayout.LayoutParams(-1, -2));

        wrapper.addView(drawer);
        row.setOnClickListener(v -> toggleBackgroundDrawer(isGeneral, wrapper));
        card.addView(wrapper);
        controls.add(row);

        if (isGeneral) {
            bgGeneralDrawerWrapper = wrapper;
            bgGeneralDrawerNote = noteView;
            generalDrawerValue = value;
            generalDrawerBody = drawer;
            generalDrawerArrow = arrow;
        } else {
            bgShadeDrawerWrapper = wrapper;
            shadeDrawerValue = value;
            shadeDrawerBody = drawer;
            shadeDrawerArrow = arrow;
        }
    }

    private void toggleBackgroundDrawer(boolean isGeneral, View wrapper) {
        View targetBody = isGeneral ? generalDrawerBody : shadeDrawerBody;
        ImageView targetArrow = isGeneral ? generalDrawerArrow : shadeDrawerArrow;
        View otherBody = isGeneral ? shadeDrawerBody : generalDrawerBody;
        ImageView otherArrow = isGeneral ? shadeDrawerArrow : generalDrawerArrow;
        if (targetBody == null || targetArrow == null) {
            return;
        }
        boolean opening = targetBody.getVisibility() != View.VISIBLE;
        if (opening && otherBody != null && otherBody.getVisibility() == View.VISIBLE) {
            otherBody.setVisibility(View.GONE);
            if (otherArrow != null) {
                otherArrow.setRotation(90f);
            }
        }
        targetBody.setVisibility(opening ? View.VISIBLE : View.GONE);
        targetArrow.setRotation(opening ? 270f : 90f);
        if (opening) {
            wrapper.post(() -> wrapper.requestRectangleOnScreen(
                    new Rect(0, 0, wrapper.getWidth(), wrapper.getHeight()), false));
        }
    }

    private void updateBackgroundDrawerSummaries() {
        if (layerBlurSlider == null) {
            return;
        }
        SurfaceOptions.BackgroundParams std = SurfaceOptions.BackgroundParams.STANDARD;
        if (generalDrawerValue != null) {
            int blur = layerBlurSlider.getProgress();
            int brightness = brightnessSlider.getProgress();
            int contrast = contrastSlider.getProgress();
            int saturation = saturationSlider.getProgress();
            boolean standardGeneral = blur == std.layerBlur() && brightness == std.brightness()
                    && contrast == std.contrast() && saturation == std.saturation();
            generalDrawerValue.setText(standardGeneral ? "标准"
                    : "模糊 " + blur + "% · 亮度 " + brightness + "%");
        }
        if (shadeDrawerValue != null) {
            int transparency = transparencySlider.getProgress();
            int backdropBlur = backdropBlurSlider.getProgress();
            boolean standardShade = transparency == std.transparency() && backdropBlur == std.backdropBlur();
            shadeDrawerValue.setText(standardShade ? "标准"
                    : "透明 " + transparency + "% · 模糊 " + backdropBlur + "%");
        }
    }

    private void materialParamsControls(LinearLayout page, LinearLayout glassPage,
            LinearLayout solidPage, LinearLayout gradientPage) {
        LinearLayout previewCard = ui.group(page);
        matPreviewCard = previewCard;
        previewCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        previewCard.addView(buildMaterialPreview(MATERIAL_PREVIEW_ALL), previewLayoutParams(168));
        TextView previewTip = ui.text(
                "统一作用于所有选用「液态玻璃」、「玻璃」、「纯色」或「主题色渐变」的通知、控制中心、音量条、电源滑块、图标与系统卡片。",
                12.5f, ui.secondary);
        previewCard.addView(previewTip);

        LinearLayout drawerCard = ui.group(page);
        LinearLayout.LayoutParams drawerLp = (LinearLayout.LayoutParams) drawerCard.getLayoutParams();
        if (drawerLp != null && drawerLp.topMargin < dp(12)) {
            drawerLp.topMargin = dp(12);
        }
        matDrawerCard = drawerCard;
        cardGroups.add(drawerCard);

        addMaterialSubPageEntry(drawerCard, "玻璃 / 液态玻璃",
                "高光、底色、模糊与颗粒通用，折射动态光用于液态",
                false, MATERIAL_GLASS_PAGE, 0);
        addMaterialSubPageEntry(drawerCard, "纯色参数",
                "不透明度、亮度、饱和度与描边强度",
                true, MATERIAL_SOLID_PAGE, 1);
        addMaterialSubPageEntry(drawerCard, "主题色渐变参数",
                "纹饰强度、边缘光晕、渐变深浅与渐变饱和度",
                true, MATERIAL_GRADIENT_PAGE, 2);
        matParamsEmptyCard = addEmptyStateCard(page, "当前未启用任何液态玻璃、纯色或主题色渐变样式，暂无可调节的材质参数");

        // Subpage 1: 玻璃 / 液态玻璃
        LinearLayout glassPreviewCard = ui.group(glassPage);
        glassPreviewCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        glassPreviewCard.addView(buildMaterialPreview(MATERIAL_PREVIEW_GLASS), previewLayoutParams(148));
        TextView glassPreviewTip = ui.text(
                "上方通用参数同时作用于「液态玻璃」与「玻璃」；下方折叠栏仅作用于「液态玻璃」。",
                12.5f, ui.secondary);
        glassPreviewCard.addView(glassPreviewTip);

        LinearLayout glassSharedCard = ui.group(glassPage);
        LinearLayout.LayoutParams glassSharedLp = (LinearLayout.LayoutParams) glassSharedCard.getLayoutParams();
        if (glassSharedLp != null && glassSharedLp.topMargin < dp(12)) {
            glassSharedLp.topMargin = dp(12);
        }
        glassSharedCard.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout glassPresets = ui.horizontal();
        glassPresets.setPadding(0, 0, 0, dp(10));
        addMaterialPresetChip(glassPresets, "通透", false, () -> applyGlassPreset(115, 90, 60, 110, 55, 0));
        addMaterialPresetChip(glassPresets, "标准", true, () -> applyGlassPreset(100, 100, 100, 100, 100, 0));
        addMaterialPresetChip(glassPresets, "磨砂", true, () -> applyGlassPreset(70, 50, 165, 65, 165, 22));
        addMaterialPresetChip(glassPresets, "去高光", true, () -> applyGlassPreset(80, 0, 140, 0, 140, 10));
        glassSharedCard.addView(glassPresets, new LinearLayout.LayoutParams(-1, -2));

        TextView sharedGroupLabel = ui.text("通用参数（高光、底色、模糊、磨砂颗粒）", 12.5f, ui.secondary);
        sharedGroupLabel.setPadding(0, 0, 0, dp(4));
        glassSharedCard.addView(sharedGroupLabel);
        LinearLayout glassSharedRow1 = sliderRow(glassSharedCard);
        glassSpecularSlider = materialSlider(glassSharedRow1, "高光亮边",
                MaterialParams.GLASS_MIN, MaterialParams.GLASS_MAX, false);
        glassTintSlider = materialSlider(glassSharedRow1, "底色浓度",
                MaterialParams.GLASS_MIN, MaterialParams.GLASS_MAX, true);
        LinearLayout glassSharedRow2 = sliderRow(glassSharedCard);
        glassBlurSlider = materialSlider(glassSharedRow2, "玻璃模糊",
                MaterialParams.GLASS_MIN, MaterialParams.GLASS_MAX, false);
        glassGrainSlider = materialSlider(glassSharedRow2, "磨砂颗粒",
                MaterialParams.GLASS_GRAIN_MIN, MaterialParams.GLASS_GRAIN_MAX, true);
        addMaterialResetFooter(glassSharedCard, () -> {
            MaterialParams cur = readMaterialSliders();
            applyGlassPreset(cur.glassRefraction(), cur.glassDispersion(), 100, 100, 100,
                    cur.glassGyroEnabled(), cur.glassGyroSensitivity(), cur.glassDiurnalLight(),
                    MaterialParams.DEFAULT_GLASS_GRAIN);
        });

        LinearLayout liquidFoldCard = ui.group(glassPage);
        LinearLayout.LayoutParams liquidFoldLp = (LinearLayout.LayoutParams) liquidFoldCard.getLayoutParams();
        if (liquidFoldLp != null && liquidFoldLp.topMargin < dp(12)) {
            liquidFoldLp.topMargin = dp(12);
        }
        LinearLayout liquidOnlyContent = ui.column();
        liquidOnlyContent.setPadding(dp(12), dp(10), dp(12), dp(6));
        LinearLayout glassRow1 = sliderRow(liquidOnlyContent);
        glassRefractionSlider = materialSlider(glassRow1, "折射强度",
                MaterialParams.GLASS_MIN, MaterialParams.GLASS_MAX, false);
        glassDispersionSlider = materialSlider(glassRow1, "色散强度",
                MaterialParams.GLASS_MIN, MaterialParams.GLASS_MAX, true);

        liquidOnlyContent.addView(ui.divider(4));
        glassGyroSwitch = materialDrawerSwitch(liquidOnlyContent, "陀螺仪流光",
                "倾斜手机时高光与折射随角度平滑流动，息屏自动休眠",
                checked -> onDynamicLightToggleChanged());
        LinearLayout glassGyroSensRow = sliderRow(liquidOnlyContent);
        glassGyroSensitivitySlider = materialSlider(glassGyroSensRow, "流光灵敏度",
                MaterialParams.GLASS_GYRO_SENSITIVITY_MIN, MaterialParams.GLASS_GYRO_SENSITIVITY_MAX, false);
        glassDiurnalSwitch = materialDrawerSwitch(liquidOnlyContent, "昼夜自然光",
                "按本地时间与季节日出日落平滑过渡日光与月光，无需定位",
                checked -> onDynamicLightToggleChanged());
        addLiquidGlassFoldSection(liquidFoldCard, liquidOnlyContent, () -> {
            MaterialParams cur = readMaterialSliders();
            applyGlassPreset(100, 100, cur.glassBlur(), cur.glassSpecular(), cur.glassTint(),
                    MaterialParams.DEFAULT_GLASS_GYRO_ENABLED,
                    MaterialParams.DEFAULT_GLASS_GYRO_SENSITIVITY,
                    MaterialParams.DEFAULT_GLASS_DIURNAL_LIGHT,
                    cur.glassGrain());
        });

        // Subpage 2: 纯色参数
        LinearLayout solidPreviewCard = ui.group(solidPage);
        solidPreviewCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        solidPreviewCard.addView(buildMaterialPreview(MATERIAL_PREVIEW_SOLID), previewLayoutParams(148));
        TextView solidPreviewTip = ui.text(
                "调节纯色通知、控制中心、音量条、电源滑块与系统卡片的不透明度、亮度、饱和度与描边。",
                12.5f, ui.secondary);
        solidPreviewCard.addView(solidPreviewTip);

        LinearLayout solidCard = ui.group(solidPage);
        LinearLayout.LayoutParams solidCardLp = (LinearLayout.LayoutParams) solidCard.getLayoutParams();
        if (solidCardLp != null && solidCardLp.topMargin < dp(12)) {
            solidCardLp.topMargin = dp(12);
        }
        solidCard.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout solidPresets = ui.horizontal();
        solidPresets.setPadding(0, 0, 0, dp(10));
        addMaterialPresetChip(solidPresets, "标准", false, () -> applySolidPreset(
                MaterialParams.DEFAULT_SOLID_ALPHA, MaterialParams.DEFAULT_SOLID_BRIGHTNESS,
                MaterialParams.DEFAULT_SOLID_SATURATION, MaterialParams.DEFAULT_SOLID_BORDER));
        addMaterialPresetChip(solidPresets, "柔亮", true, () -> applySolidPreset(88, 118, 78, 110));
        addMaterialPresetChip(solidPresets, "深邃", true, () -> applySolidPreset(92, 74, 104, 125));
        addMaterialPresetChip(solidPresets, "微透", true, () -> applySolidPreset(64, 102, 82, 155));
        solidCard.addView(solidPresets, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout solidRow1 = sliderRow(solidCard);
        solidAlphaSlider = materialSlider(solidRow1, "不透明度",
                MaterialParams.SOLID_ALPHA_MIN, MaterialParams.SOLID_ALPHA_MAX, false);
        solidBrightnessSlider = materialSlider(solidRow1, "纯色亮度",
                MaterialParams.SOLID_BRIGHTNESS_MIN, MaterialParams.SOLID_BRIGHTNESS_MAX, true);
        LinearLayout solidRow2 = sliderRow(solidCard);
        solidSaturationSlider = materialSlider(solidRow2, "纯色饱和度",
                MaterialParams.SOLID_SATURATION_MIN, MaterialParams.SOLID_SATURATION_MAX, false);
        solidBorderSlider = materialSlider(solidRow2, "描边强度",
                MaterialParams.SOLID_BORDER_MIN, MaterialParams.SOLID_BORDER_MAX, true);
        addMaterialResetFooter(solidCard, () -> applySolidPreset(
                MaterialParams.DEFAULT_SOLID_ALPHA, MaterialParams.DEFAULT_SOLID_BRIGHTNESS,
                MaterialParams.DEFAULT_SOLID_SATURATION, MaterialParams.DEFAULT_SOLID_BORDER));

        // Subpage 3: 主题色渐变参数
        LinearLayout gradientPreviewCard = ui.group(gradientPage);
        gradientPreviewCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        gradientPreviewCard.addView(buildMaterialPreview(MATERIAL_PREVIEW_GRADIENT), previewLayoutParams(148));
        TextView gradientPreviewTip = ui.text(
                "调节主题色渐变材质的纹饰强度、边缘光晕、渐变深浅与渐变饱和度。",
                12.5f, ui.secondary);
        gradientPreviewCard.addView(gradientPreviewTip);

        LinearLayout gradientCard = ui.group(gradientPage);
        LinearLayout.LayoutParams gradientCardLp = (LinearLayout.LayoutParams) gradientCard.getLayoutParams();
        if (gradientCardLp != null && gradientCardLp.topMargin < dp(12)) {
            gradientCardLp.topMargin = dp(12);
        }
        gradientCard.setPadding(dp(14), dp(12), dp(14), dp(6));
        LinearLayout gradientPresets = ui.horizontal();
        gradientPresets.setPadding(0, 0, 0, dp(10));
        addMaterialPresetChip(gradientPresets, "标准", false, () -> applyGradientPreset(
                MaterialParams.DEFAULT_GRADIENT_ORNAMENT, MaterialParams.DEFAULT_GRADIENT_GLOW,
                MaterialParams.DEFAULT_GRADIENT_CONTRAST, MaterialParams.DEFAULT_GRADIENT_SATURATION));
        addMaterialPresetChip(gradientPresets, "清雅", true, () -> applyGradientPreset(60, 85, 80, 85));
        addMaterialPresetChip(gradientPresets, "浓烈", true, () -> applyGradientPreset(100, 145, 130, 125));
        addMaterialPresetChip(gradientPresets, "纯渐变", true, () -> applyGradientPreset(0, 100, 100, 100));
        gradientCard.addView(gradientPresets, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout gradientRow1 = sliderRow(gradientCard);
        gradientOrnamentSlider = materialSlider(gradientRow1, "纹饰强度",
                MaterialParams.GRADIENT_ORNAMENT_MIN, MaterialParams.GRADIENT_ORNAMENT_MAX, false);
        gradientGlowSlider = materialSlider(gradientRow1, "边缘光晕",
                MaterialParams.GRADIENT_GLOW_MIN, MaterialParams.GRADIENT_GLOW_MAX, true);
        LinearLayout gradientRow2 = sliderRow(gradientCard);
        gradientContrastSlider = materialSlider(gradientRow2, "渐变深浅",
                MaterialParams.GRADIENT_CONTRAST_MIN, MaterialParams.GRADIENT_CONTRAST_MAX, false);
        gradientSaturationSlider = materialSlider(gradientRow2, "渐变饱和度",
                MaterialParams.GRADIENT_SATURATION_MIN, MaterialParams.GRADIENT_SATURATION_MAX, true);
        addMaterialResetFooter(gradientCard, () -> applyGradientPreset(
                MaterialParams.DEFAULT_GRADIENT_ORNAMENT, MaterialParams.DEFAULT_GRADIENT_GLOW,
                MaterialParams.DEFAULT_GRADIENT_CONTRAST, MaterialParams.DEFAULT_GRADIENT_SATURATION));

        loadMaterialSliders(materialParams);
    }

    private void addMaterialSubPageEntry(LinearLayout card, String label, String note, boolean withDivider,
            int destination, int entryIndex) {
        LinearLayout wrapper = ui.column();
        if (withDivider) {
            wrapper.addView(ui.divider(4));
        }
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text(label, 16, ui.primary);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        if (note != null) {
            texts.addView(secondaryNote(note));
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.settings_icon_chevron_right);
        arrow.setImageTintList(ColorStateList.valueOf(ui.secondary));
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        arrowLp.setMarginStart(dp(6));
        row.addView(arrow, arrowLp);

        row.setOnClickListener(v -> navigate(destination));
        wrapper.addView(row);
        card.addView(wrapper);
        controls.add(row);

        if (entryIndex == 0) {
            matGlassDrawerWrapper = wrapper;
        } else if (entryIndex == 1) {
            matSolidDrawerWrapper = wrapper;
        } else {
            matGradientDrawerWrapper = wrapper;
        }
    }

    private void addMaterialResetFooter(LinearLayout card, Runnable onReset) {
        card.addView(ui.divider(8));
        TextView resetBtn = ui.text("恢复默认", 14, ui.secondary);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setMinHeight(dp(40));
        resetBtn.setBackground(ui.ripple(12));
        resetBtn.setOnClickListener(v -> onReset.run());
        card.addView(resetBtn, new LinearLayout.LayoutParams(-1, -2));
        controls.add(resetBtn);
    }

    private void addLiquidGlassFoldSection(LinearLayout card, View content, Runnable onReset) {
        LinearLayout row = paddedRow(12);
        row.setBackground(ui.ripple(14));
        LinearLayout texts = ui.column();
        TextView titleView = ui.text("液态玻璃专属参数", 16, ui.primary);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(titleView);
        texts.addView(secondaryNote("折射强度、色散强度、陀螺仪流光与昼夜自然光"));
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        FrameLayout endSlot = new FrameLayout(this);
        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(-2, -2);
        endLp.setMarginStart(dp(6));
        row.addView(endSlot, endLp);

        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.settings_icon_chevron_right);
        arrow.setImageTintList(ColorStateList.valueOf(ui.secondary));
        arrow.setRotation(90f);
        endSlot.addView(arrow, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        card.addView(row);

        LinearLayout drawer = ui.column();
        drawer.setVisibility(View.GONE);
        drawer.setPadding(dp(4), 0, dp(4), dp(4));
        drawer.addView(ui.divider(10));
        drawer.addView(content, new LinearLayout.LayoutParams(-1, -2));
        drawer.addView(ui.divider(10));

        LinearLayout drawerActions = ui.horizontal();
        drawerActions.setPadding(0, dp(4), 0, dp(2));
        TextView resetBtn = ui.text("恢复默认", 14, ui.secondary);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setMinHeight(dp(40));
        resetBtn.setBackground(ui.ripple(12));
        resetBtn.setOnClickListener(v -> onReset.run());
        drawerActions.addView(resetBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        controls.add(resetBtn);

        TextView collapseBtn = ui.text("收起", 14, ui.accent);
        collapseBtn.setTypeface(null, Typeface.BOLD);
        collapseBtn.setGravity(Gravity.CENTER);
        collapseBtn.setMinHeight(dp(40));
        collapseBtn.setBackground(ui.ripple(12));
        collapseBtn.setOnClickListener(v -> toggleLiquidGlassFoldSection(card));
        drawerActions.addView(collapseBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        drawerCollapseButtons.add(collapseBtn);
        drawer.addView(drawerActions, new LinearLayout.LayoutParams(-1, -2));

        card.addView(drawer);
        row.setOnClickListener(v -> toggleLiquidGlassFoldSection(card));
        controls.add(row);

        liquidGlassDrawerBody = drawer;
        liquidGlassDrawerArrow = arrow;
    }

    private void toggleLiquidGlassFoldSection(View card) {
        if (liquidGlassDrawerBody == null || liquidGlassDrawerArrow == null) {
            return;
        }
        boolean opening = liquidGlassDrawerBody.getVisibility() != View.VISIBLE;
        liquidGlassDrawerBody.setVisibility(opening ? View.VISIBLE : View.GONE);
        liquidGlassDrawerArrow.setRotation(opening ? 270f : 90f);
        if (opening) {
            GlassDynamicLight.refreshDiurnal();
            invalidateMaterialPreviews();
            card.post(() -> card.requestRectangleOnScreen(
                    new Rect(0, 0, card.getWidth(), card.getHeight()), false));
        }
    }

    private void invalidateMaterialPreviews() {
        if (materialPreviewCanvas != null) materialPreviewCanvas.invalidate();
        if (materialGlassPreviewCanvas != null) materialGlassPreviewCanvas.invalidate();
        if (materialSolidPreviewCanvas != null) materialSolidPreviewCanvas.invalidate();
        if (materialGradientPreviewCanvas != null) materialGradientPreviewCanvas.invalidate();
        if (themePresetPreview != null) themePresetPreview.invalidate();
    }

    private void updateMaterialDrawerSummaries() {
        MaterialParams mp = readMaterialSliders();
        if (glassDrawerValue != null) {
            boolean standardOptical = mp.glassRefraction() == 100 && mp.glassDispersion() == 100
                    && mp.glassBlur() == 100 && mp.glassSpecular() == 100 && mp.glassTint() == 100
                    && mp.glassGrain() == MaterialParams.DEFAULT_GLASS_GRAIN;
            boolean standardDynamic = mp.glassGyroEnabled() == MaterialParams.DEFAULT_GLASS_GYRO_ENABLED
                    && mp.glassGyroSensitivity() == MaterialParams.DEFAULT_GLASS_GYRO_SENSITIVITY
                    && mp.glassDiurnalLight() == MaterialParams.DEFAULT_GLASS_DIURNAL_LIGHT;
            if (standardOptical && standardDynamic) {
                glassDrawerValue.setText("标准");
            } else if (standardOptical) {
                if (mp.isGlassGyroEnabled() && mp.isGlassDiurnalLightEnabled()) {
                    glassDrawerValue.setText("陀螺仪 · 昼夜光");
                } else if (mp.isGlassGyroEnabled()) {
                    glassDrawerValue.setText("陀螺仪 " + mp.glassGyroSensitivity() + "%");
                } else if (mp.isGlassDiurnalLightEnabled()) {
                    glassDrawerValue.setText("昼夜自然光");
                } else {
                    glassDrawerValue.setText("灵敏度 " + mp.glassGyroSensitivity() + "%");
                }
            } else if (mp.hasDynamicGlassLight()) {
                glassDrawerValue.setText("高光 " + mp.glassSpecular() + "% · 动态光");
            } else if (mp.glassGrain() > 0) {
                glassDrawerValue.setText("模糊 " + mp.glassBlur() + "% · 颗粒 " + mp.glassGrain() + "%");
            } else {
                glassDrawerValue.setText("高光 " + mp.glassSpecular() + "% · 浓度 " + mp.glassTint() + "%");
            }
        }
        if (liquidGlassDrawerValue != null) {
            boolean standardLiquidOptical = mp.glassRefraction() == 100 && mp.glassDispersion() == 100;
            boolean standardDynamic = mp.glassGyroEnabled() == MaterialParams.DEFAULT_GLASS_GYRO_ENABLED
                    && mp.glassGyroSensitivity() == MaterialParams.DEFAULT_GLASS_GYRO_SENSITIVITY
                    && mp.glassDiurnalLight() == MaterialParams.DEFAULT_GLASS_DIURNAL_LIGHT;
            if (standardLiquidOptical && standardDynamic) {
                liquidGlassDrawerValue.setText("标准");
            } else if (standardLiquidOptical) {
                if (mp.isGlassGyroEnabled() && mp.isGlassDiurnalLightEnabled()) {
                    liquidGlassDrawerValue.setText("陀螺仪 · 昼夜光");
                } else if (mp.isGlassGyroEnabled()) {
                    liquidGlassDrawerValue.setText("陀螺仪 " + mp.glassGyroSensitivity() + "%");
                } else if (mp.isGlassDiurnalLightEnabled()) {
                    liquidGlassDrawerValue.setText("昼夜自然光");
                } else {
                    liquidGlassDrawerValue.setText("灵敏度 " + mp.glassGyroSensitivity() + "%");
                }
            } else {
                liquidGlassDrawerValue.setText("折射 " + mp.glassRefraction() + "% · 色散 " + mp.glassDispersion() + "%");
            }
        }
        if (solidDrawerValue != null) {
            boolean standardSolid = mp.solidAlpha() == MaterialParams.DEFAULT_SOLID_ALPHA
                    && mp.solidBrightness() == MaterialParams.DEFAULT_SOLID_BRIGHTNESS
                    && mp.solidSaturation() == MaterialParams.DEFAULT_SOLID_SATURATION
                    && mp.solidBorder() == MaterialParams.DEFAULT_SOLID_BORDER;
            solidDrawerValue.setText(standardSolid ? "标准"
                    : "不透明度 " + mp.solidAlpha() + "% · 亮度 " + mp.solidBrightness() + "%");
        }
        if (gradientDrawerValue != null) {
            boolean standardGradient = mp.gradientOrnament() == MaterialParams.DEFAULT_GRADIENT_ORNAMENT
                    && mp.gradientGlow() == MaterialParams.DEFAULT_GRADIENT_GLOW
                    && mp.gradientContrast() == MaterialParams.DEFAULT_GRADIENT_CONTRAST
                    && mp.gradientSaturation() == MaterialParams.DEFAULT_GRADIENT_SATURATION;
            gradientDrawerValue.setText(standardGradient ? "标准"
                    : "纹饰 " + mp.gradientOrnament() + "% · 饱和 " + mp.gradientSaturation() + "%");
        }
    }

    private void addMaterialPresetChip(LinearLayout row, String label, boolean withMargin, Runnable onTap) {
        TextView chip = ui.text(label, 12.5f, ui.primary);
        chip.setTypeface(null, Typeface.BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(ui.shape(ui.selection, 12));
        chip.setOnClickListener(v -> onTap.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        if (withMargin) {
            lp.leftMargin = dp(6);
        }
        row.addView(chip, lp);
        controls.add(chip);
    }

    private FrameLayout buildMaterialPreview(int previewMode) {
        FrameLayout frame = previewFrame();
        View previewCanvas = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Rect glassBounds = new Rect();
            private final Rect flatGlassBounds = new Rect();
            private final Rect solidBounds = new Rect();
            private final Rect gradientBounds = new Rect();
            private final RectF rectF = new RectF();
            private final Path cardPath = new Path();
            private final float[] corners = new float[4];

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                Bitmap wallpaper = surfaces != null && surfaces.background() == SurfaceOptions.COLOR
                        ? null : loadPreviewWallpaper();
                drawBackdrop(canvas, w, h, wallpaper);

                MaterialParams mp = readMaterialSliders();
                MaterialParams.setActive(mp);

                int pad = dp(12);
                int cardH = Math.max(1, h - pad * 2);
                float radius = ui.dpF(18);

                if (previewMode == MATERIAL_PREVIEW_GLASS) {
                    int gap = dp(10);
                    int cardW = Math.max(1, (w - pad * 2 - gap) / 2);
                    glassBounds.set(pad, pad, pad + cardW, pad + cardH);
                    flatGlassBounds.set(pad + cardW + gap, pad, w - pad, pad + cardH);
                    drawGlassCard(canvas, w, h, wallpaper, mp, glassBounds, radius, true);
                    drawFlatGlassCard(canvas, w, h, wallpaper, mp, flatGlassBounds, radius, false);
                } else if (previewMode == MATERIAL_PREVIEW_SOLID) {
                    solidBounds.set(pad, pad, w - pad, pad + cardH);
                    drawSolidCard(canvas, mp, solidBounds, radius, false);
                } else if (previewMode == MATERIAL_PREVIEW_GRADIENT) {
                    gradientBounds.set(pad, pad, w - pad, pad + cardH);
                    drawGradientCard(canvas, mp, gradientBounds, radius, false);
                } else {
                    int gridPad = dp(10);
                    int gap = dp(8);
                    int cardW = Math.max(1, (w - gridPad * 2 - gap) / 2);
                    int rowH = Math.max(1, (h - gridPad * 2 - gap) / 2);
                    float gridRadius = ui.dpF(15);
                    int col2Left = gridPad + cardW + gap;
                    int row2Top = gridPad + rowH + gap;
                    glassBounds.set(gridPad, gridPad, gridPad + cardW, gridPad + rowH);
                    flatGlassBounds.set(col2Left, gridPad, w - gridPad, gridPad + rowH);
                    solidBounds.set(gridPad, row2Top, gridPad + cardW, h - gridPad);
                    gradientBounds.set(col2Left, row2Top, w - gridPad, h - gridPad);
                    drawGlassCard(canvas, w, h, wallpaper, mp, glassBounds, gridRadius, true);
                    drawFlatGlassCard(canvas, w, h, wallpaper, mp, flatGlassBounds, gridRadius, true);
                    drawSolidCard(canvas, mp, solidBounds, gridRadius, true);
                    drawGradientCard(canvas, mp, gradientBounds, gridRadius, true);
                }
            }

            private void drawGlassCard(Canvas canvas, int w, int h, Bitmap wallpaper,
                    MaterialParams mp, Rect bounds, float radius, boolean compact) {
                rectF.set(bounds);
                cardPath.rewind();
                cardPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);
                LiquidGlass.setUniformRadius(corners, radius);
                boolean refracted = LiquidGlass.drawRefractedBackdrop(canvas, this, bounds,
                        corners, cardPath, 6f, 20f, 24f, .42f, 255,
                        (recording, padded) -> {
                            drawBackdrop(recording, w, h, wallpaper);
                            return true;
                        });
                LiquidGlass.drawSpecularOverlay(canvas, this, bounds, corners, cardPath,
                        true, !refracted, 255, 0x42101826);

                String dynamicStatus = !compact ? GlassDynamicLight.previewStatusText(mp) : "";
                boolean hasDynamicStatus = !dynamicStatus.isEmpty();
                float cy = bounds.top + bounds.height() * (hasDynamicStatus ? 0.37f : 0.46f);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(ui.dpF(compact ? 12.5f : 15f));
                textPaint.setColor(Color.WHITE);
                canvas.drawText("液态玻璃", bounds.exactCenterX(), cy, textPaint);

                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(ui.dpF(compact ? 10f : 11.5f));
                textPaint.setColor(0xd8ffffff);
                String sub = compact
                        ? "高光 " + mp.glassSpecular() + "%"
                        : "折射 " + mp.glassRefraction() + "% · 模糊 " + mp.glassBlur()
                                + "% · 高光 " + mp.glassSpecular() + "%";
                canvas.drawText(sub, bounds.exactCenterX(), cy + ui.dpF(compact ? 18 : 21), textPaint);
                if (hasDynamicStatus) {
                    textPaint.setTextSize(ui.dpF(10.5f));
                    textPaint.setColor(0xf0eef6ff);
                    canvas.drawText(dynamicStatus, bounds.exactCenterX(), cy + ui.dpF(39), textPaint);
                }
            }

            private void drawFlatGlassCard(Canvas canvas, int w, int h, Bitmap wallpaper,
                    MaterialParams mp, Rect bounds, float radius, boolean compact) {
                rectF.set(bounds);
                cardPath.rewind();
                cardPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);
                LiquidGlass.drawFlatGlassBackdrop(canvas, this, bounds, cardPath, 255,
                        (recording, padded) -> {
                            drawBackdrop(recording, w, h, wallpaper);
                            return true;
                        });
                LiquidGlass.drawFlatGlassOverlay(canvas, this, bounds, cardPath, 255, false);

                float cy = bounds.top + bounds.height() * (compact ? 0.46f : 0.38f);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(ui.dpF(compact ? 12.5f : 15f));
                textPaint.setColor(Color.WHITE);
                canvas.drawText("玻璃", bounds.exactCenterX(), cy, textPaint);

                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(ui.dpF(compact ? 10f : 11f));
                textPaint.setColor(0xd8ffffff);
                if (compact) {
                    canvas.drawText("模糊 " + mp.glassBlur() + "% · 颗粒 " + mp.glassGrain() + "%",
                            bounds.exactCenterX(), cy + ui.dpF(18), textPaint);
                } else {
                    canvas.drawText("高光 " + mp.glassSpecular() + "% · 底色 " + mp.glassTint() + "%",
                            bounds.exactCenterX(), cy + ui.dpF(19), textPaint);
                    canvas.drawText("模糊 " + mp.glassBlur() + "% · 颗粒 " + mp.glassGrain() + "%",
                            bounds.exactCenterX(), cy + ui.dpF(35), textPaint);
                }
            }

            private void drawSolidCard(Canvas canvas, MaterialParams mp, Rect bounds,
                    float radius, boolean compact) {
                rectF.set(bounds);
                cardPath.rewind();
                cardPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);
                int solidColor = previewSolidColor(mp, resolveThemeColor(), false);
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(solidColor);
                canvas.drawPath(cardPath, paint);
                int borderAlpha = mp.scaleBorderAlpha(0x36);
                if (borderAlpha > 0) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(ui.dpF(1.3f));
                    paint.setColor((borderAlpha << 24) | 0x00ffffff);
                    canvas.drawPath(cardPath, paint);
                }

                float cy = bounds.top + bounds.height() * 0.46f;
                double lum = Color.luminance(0xff000000 | (solidColor & 0x00ffffff));
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(ui.dpF(compact ? 12.5f : 15f));
                textPaint.setColor(lum > 0.55 ? 0xff101826 : Color.WHITE);
                canvas.drawText(compact ? "纯色" : "纯色效果", bounds.exactCenterX(), cy, textPaint);

                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(ui.dpF(compact ? 10f : 11.5f));
                textPaint.setColor(lum > 0.55 ? 0xb0101826 : 0xd8ffffff);
                String sub = compact
                        ? "透明 " + mp.solidAlpha() + "%"
                        : "不透明度 " + mp.solidAlpha() + "% · 亮度 " + mp.solidBrightness()
                                + "% · 描边 " + mp.solidBorder() + "%";
                canvas.drawText(sub, bounds.exactCenterX(), cy + ui.dpF(compact ? 18 : 22), textPaint);
            }

            private void drawGradientCard(Canvas canvas, MaterialParams mp, Rect bounds,
                    float radius, boolean compact) {
                rectF.set(bounds);
                cardPath.rewind();
                cardPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);
                int sampleBase = appearance != null && appearance.colorEnabled()
                        ? resolveThemeColor() : RenderOptions.DEFAULT_COLOR;
                float[] hsl = new float[3];
                Color.colorToHSV(0xff000000 | (sampleBase & 0x00ffffff), hsl);
                int c0 = Color.HSVToColor(new float[]{
                        (hsl[0] + 350f) % 360f,
                        Math.max(0.22f, Math.min(0.85f, hsl[1] * 0.85f)),
                        Math.max(0.45f, Math.min(0.95f, hsl[2] * 1.15f))
                });
                int c1 = Color.HSVToColor(new float[]{
                        hsl[0],
                        Math.max(0.28f, Math.min(0.95f, hsl[1] * 1.05f)),
                        Math.max(0.32f, Math.min(0.88f, hsl[2] * 0.96f))
                });
                int c2 = Color.HSVToColor(new float[]{
                        (hsl[0] + 18f) % 360f,
                        Math.max(0.32f, Math.min(1f, hsl[1] * 1.15f)),
                        Math.max(0.22f, Math.min(0.74f, hsl[2] * 0.72f))
                });
                int g0 = 0xc6000000 | mp.adjustGradientRgb(c0);
                int g1 = 0xba000000 | mp.adjustGradientRgb(c1);
                int g2 = 0xc4000000 | mp.adjustGradientRgb(c2);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                paint.setAlpha(255);
                paint.setShader(new android.graphics.LinearGradient(
                        bounds.left, bounds.top, bounds.right, bounds.bottom,
                        new int[]{g0, g1, g2}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(cardPath, paint);
                paint.setShader(new android.graphics.RadialGradient(
                        bounds.left + bounds.width() * 0.24f,
                        bounds.top + bounds.height() * 0.16f,
                        Math.max(bounds.width(), bounds.height()) * 0.85f,
                        new int[]{0x28ffffff, 0x0affffff, 0x00ffffff},
                        new float[]{0f, 0.48f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawPath(cardPath, paint);
                paint.setShader(null);

                canvas.save();
                canvas.clipPath(cardPath);
                int ornament = LockWallpaper.resolveControlCenterOrnament(ControlActivity.this);
                int ornAlpha = mp.scaleGradientOrnamentAlpha(0x58);
                if (ornAlpha > 0) {
                    float minSide = Math.min(bounds.width(), bounds.height());
                    float d1 = minSide * (compact ? 0.24f : 0.26f);
                    ThemeGradientOrnaments.drawPreviewOrnament(canvas,
                            bounds.right - d1 * 0.32f, bounds.top + d1 * 0.34f,
                            d1, ornAlpha, ornament, true);
                    float d2 = d1 * 0.62f;
                    ThemeGradientOrnaments.drawPreviewOrnament(canvas,
                            bounds.left + d2 * 0.42f, bounds.bottom - d2 * 0.36f,
                            d2, Math.max(1, Math.round(ornAlpha * 0.68f)), ornament, false);
                    float d3 = d1 * 0.40f;
                    ThemeGradientOrnaments.drawPreviewOrnament(canvas,
                            bounds.right - d1 * 1.12f, bounds.top + d1 * 0.78f,
                            d3, Math.max(1, Math.round(ornAlpha * 0.46f)), ornament, true);
                }

                int glowOuter = mp.scaleGradientGlowAlpha(0x14);
                int glowMid = mp.scaleGradientGlowAlpha(0x20);
                int glowInner = mp.scaleGradientGlowAlpha(0x2c);
                int glowRim = mp.scaleGradientGlowAlpha(0x56);
                paint.setStyle(Paint.Style.STROKE);
                if (glowOuter > 0) {
                    paint.setStrokeWidth(ui.dpF(compact ? 7f : 9f));
                    paint.setColor((glowOuter << 24) | 0x00ffffff);
                    canvas.drawPath(cardPath, paint);
                }
                if (glowMid > 0) {
                    paint.setStrokeWidth(ui.dpF(compact ? 4.2f : 5.4f));
                    paint.setColor((glowMid << 24) | 0x00ffffff);
                    canvas.drawPath(cardPath, paint);
                }
                if (glowInner > 0) {
                    paint.setStrokeWidth(ui.dpF(compact ? 2.2f : 2.8f));
                    paint.setColor((glowInner << 24) | 0x00ffffff);
                    canvas.drawPath(cardPath, paint);
                }
                if (glowRim > 0) {
                    paint.setStrokeWidth(ui.dpF(1.1f));
                    paint.setShader(new android.graphics.LinearGradient(
                            bounds.left, bounds.top, bounds.right, bounds.bottom,
                            (glowRim << 24) | 0x00ffffff,
                            (Math.max(1, glowRim / 2) << 24) | 0x00ffffff,
                            Shader.TileMode.CLAMP));
                    canvas.drawPath(cardPath, paint);
                    paint.setShader(null);
                }
                canvas.restore();

                float cy = bounds.top + bounds.height() * 0.46f;
                double lum = Color.luminance(g1);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(ui.dpF(compact ? 12.5f : 15f));
                textPaint.setColor(lum > 0.62 ? 0xff101826 : Color.WHITE);
                canvas.drawText("主题色渐变", bounds.exactCenterX(), cy, textPaint);

                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(ui.dpF(compact ? 10f : 11.5f));
                textPaint.setColor(lum > 0.62 ? 0xb0101826 : 0xd8ffffff);
                String sub = compact
                        ? "纹饰 " + mp.gradientOrnament() + "%"
                        : "纹饰 " + mp.gradientOrnament() + "% · 光晕 " + mp.gradientGlow()
                                + "% · 深浅 " + mp.gradientContrast() + "% · 饱和 " + mp.gradientSaturation() + "%";
                canvas.drawText(sub, bounds.exactCenterX(), cy + ui.dpF(compact ? 18 : 22), textPaint);
            }

            private void drawBackdrop(Canvas canvas, int w, int h, Bitmap wallpaper) {
                boolean solid = surfaces != null && surfaces.background() == SurfaceOptions.COLOR;
                int color = solid ? LockWallpaper.resolvePageColor(resolveThemeColor(), true, ui.dark) : 0;
                drawPreviewBackdrop(canvas, w, h, wallpaper, paint, rectF, solid, color, false);
            }
        };
        if (previewMode == MATERIAL_PREVIEW_ALL) {
            materialPreviewCanvas = previewCanvas;
        } else if (previewMode == MATERIAL_PREVIEW_GLASS) {
            materialGlassPreviewCanvas = previewCanvas;
        } else if (previewMode == MATERIAL_PREVIEW_SOLID) {
            materialSolidPreviewCanvas = previewCanvas;
        } else {
            materialGradientPreviewCanvas = previewCanvas;
        }
        frame.addView(previewCanvas, new FrameLayout.LayoutParams(-1, -1));
        return frame;
    }

    private SeekBar materialSlider(LinearLayout row, String name, int min, int max, boolean endColumn) {
        LinearLayout column = ui.column();
        LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, -2, 1f);
        if (endColumn) {
            colParams.leftMargin = dp(12);
        }
        row.addView(column, colParams);

        LinearLayout header = ui.horizontal();
        TextView label = ui.text(name, 13, ui.primary);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("100%", 13, ui.secondary);
        header.addView(value, new LinearLayout.LayoutParams(-2, -2));
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        SeekBar slider = new SeekBar(this);
        slider.setMax(max - min);
        slider.setTag(min);
        slider.setContentDescription(name);
        ui.styleSliderColors(slider);
        int pad = dp(8);
        slider.setPadding(pad, dp(2), pad, dp(2));
        slider.setThumbOffset(pad);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText((progress + min) + "%");
                updateMaterialDrawerSummaries();
                updateDependentSliderStates();
                invalidateMaterialPreviews();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                saveMaterialParams();
            }
        });
        column.addView(slider, new LinearLayout.LayoutParams(-1, dp(34)));
        controls.add(slider);
        styledSliders.add(slider);
        return slider;
    }

    private SeekBar iconParamSlider(LinearLayout row, String name, int min, int max, boolean endColumn,
            java.util.function.IntFunction<String> formatter) {
        LinearLayout column = ui.column();
        LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, -2, 1f);
        if (endColumn) {
            colParams.leftMargin = dp(12);
        }
        row.addView(column, colParams);

        LinearLayout header = ui.horizontal();
        TextView label = ui.text(name, 13, ui.primary);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text(formatter.apply(min), 13, ui.secondary);
        header.addView(value, new LinearLayout.LayoutParams(-2, -2));
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        SeekBar slider = new SeekBar(this);
        slider.setMax(max - min);
        slider.setTag(min);
        slider.setContentDescription(name);
        ui.styleSliderColors(slider);
        int pad = dp(8);
        slider.setPadding(pad, dp(2), pad, dp(2));
        slider.setThumbOffset(pad);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(formatter.apply(progress + min));
                if (fromUser && !syncing) {
                    bar.removeCallbacks(iconSliderPreviewTask);
                    bar.postDelayed(iconSliderPreviewTask, 24L);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                if (bar == thirdPartyIconGlossSlider) iconPreview.showEffect(1);
                if (bar == thirdPartyIconGradientSlider || bar == thirdPartyIconHueSlider) iconPreview.showEffect(2);
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                bar.removeCallbacks(iconSliderPreviewTask);
                if (iconPreview != null) {
                    iconPreview.updateFromSliders();
                }
                saveIconSliders();
            }
        });
        slider.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l > 0 && b - t > 0) {
                v.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                        new android.graphics.Rect(0, 0, r - l, b - t)));
            }
        });
        column.addView(slider, new LinearLayout.LayoutParams(-1, dp(34)));
        controls.add(slider);
        styledSliders.add(slider);
        return slider;
    }

    private void enableIconSlider(SeekBar slider, boolean enabled) {
        slider.setEnabled(enabled && !waiting);
        ((View) slider.getParent()).setAlpha(enabled ? 1f : .42f);
    }

    private void updateIconSliderStates() {
        boolean active = iconPreview.removeBg;
        boolean styledAdapted = iconPreview.style != ThemePreferences.ICON_STYLE_DEFAULT;
        int fx = iconPreview.tintMode;
        for (String rule : iconPreview.iconRules.split(",")) {
            int sep = rule.indexOf('=');
            if (sep > 0) fx |= IconMatte.effectMask(rule, rule.substring(0, sep), 0);
        }
        enableIconSlider(thirdPartyIconRadiusSlider, active);
        enableIconSlider(thirdPartyIconCropSlider, active);
        enableIconSlider(thirdPartyIconScaleSlider, active);
        boolean glossActive = styledAdapted || (active && (fx & 1) != 0);
        boolean gradientActive = styledAdapted || (active && (fx & 2) != 0);
        enableIconSlider(thirdPartyIconGlossSlider, glossActive);
        enableIconSlider(thirdPartyIconGradientSlider, gradientActive);
        enableIconSlider(thirdPartyIconHueSlider, gradientActive && iconPreview.gradientStrength > 0);
    }

    private void loadIconSliders() {
        setSliderValue(thirdPartyIconRadiusSlider, ThemePreferences.readThirdPartyIconRadius(this));
        setSliderValue(thirdPartyIconCropSlider, Math.round(ThemePreferences.readThirdPartyIconCrop(this) * 100f));
        setSliderValue(thirdPartyIconScaleSlider, Math.round(ThemePreferences.readThirdPartyIconScale(this) * 100f));
        setSliderValue(thirdPartyIconGlossSlider, ThemePreferences.readThirdPartyIconGlossStrength(this));
        setSliderValue(thirdPartyIconGradientSlider, ThemePreferences.readThirdPartyIconGradientStrength(this));
        setSliderValue(thirdPartyIconHueSlider, ThemePreferences.readThirdPartyIconGradientHue(this));
    }

    private void saveIconSliders() {
        if (syncing || waiting || thirdPartyIconRadiusSlider == null) {
            return;
        }
        int radius = sliderValue(thirdPartyIconRadiusSlider, ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT);
        float crop = sliderValue(thirdPartyIconCropSlider,
                Math.round(ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT * 100f)) / 100f;
        float scale = sliderValue(thirdPartyIconScaleSlider,
                Math.round(ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT * 100f)) / 100f;
        int gloss = sliderValue(thirdPartyIconGlossSlider,
                ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT);
        int gradient = sliderValue(thirdPartyIconGradientSlider,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT);
        int hue = sliderValue(thirdPartyIconHueSlider,
                ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
        sendControl(controlIntent()
                        .putExtra(THIRD_PARTY_ICON_RADIUS, radius)
                        .putExtra(THIRD_PARTY_ICON_CROP, crop)
                        .putExtra(THIRD_PARTY_ICON_SCALE, scale)
                        .putExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH, gloss)
                        .putExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH, gradient)
                        .putExtra(THIRD_PARTY_ICON_GRADIENT_HUE, hue),
                "正在保存第三方图标参数…");
    }

    private void resetIconSlidersToDefault() {
        if (waiting || thirdPartyIconRadiusSlider == null) {
            return;
        }
        boolean wasSyncing = syncing;
        syncing = true;
        try {
            setSliderValue(thirdPartyIconRadiusSlider, ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT);
            setSliderValue(thirdPartyIconCropSlider,
                    Math.round(ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT * 100f));
            setSliderValue(thirdPartyIconScaleSlider,
                    Math.round(ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT * 100f));
            setSliderValue(thirdPartyIconGlossSlider, ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT);
            setSliderValue(thirdPartyIconGradientSlider, ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT);
            setSliderValue(thirdPartyIconHueSlider, ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
        } finally {
            syncing = wasSyncing;
        }
        if (iconPreview != null) {
            iconPreview.updateFromSliders();
        }
        saveIconSliders();
    }

    private static int sliderValue(SeekBar slider, int fallback) {
        if (slider == null) {
            return fallback;
        }
        int min = slider.getTag() instanceof Integer offset ? offset : 0;
        return slider.getProgress() + min;
    }

    private static void setSliderValue(SeekBar slider, int actual) {
        if (slider == null) {
            return;
        }
        int min = slider.getTag() instanceof Integer offset ? offset : 0;
        slider.setProgress(Math.max(0, Math.min(slider.getMax(), actual - min)));
    }

    private Switch materialDrawerSwitch(LinearLayout group, String label, String note,
            Consumer<Boolean> change) {
        LinearLayout row = ui.horizontal();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        LinearLayout texts = ui.column();
        texts.addView(ui.text(label, 14, ui.primary));
        if (note != null) {
            TextView noteView = ui.text(note, 11.5f, ui.secondary);
            noteView.setPadding(0, dp(2), 0, 0);
            texts.addView(noteView);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch toggle = createStyledSwitch(change);
        toggle.setTag(row);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(-2, -2);
        swLp.setMarginStart(dp(10));
        row.addView(toggle, swLp);
        row.setOnClickListener(v -> {
            if (toggle.isEnabled()) {
                toggle.performClick();
            }
        });
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return toggle;
    }

    private void onDynamicLightToggleChanged() {
        MaterialParams next = readMaterialSliders();
        MaterialParams.setActive(next);
        GlassDynamicLight.onMaterialParamsChanged(this, next);
        if (next.isGlassDiurnalLightEnabled()) {
            GlassDynamicLight.refreshDiurnal();
        }
        updateMaterialDrawerSummaries();
        updateDependentSliderStates();
        invalidateMaterialPreviews();
        saveMaterialParams();
    }

    private void syncMaterialLightPreviewState() {
        View activeHost = screen == MATERIAL_GLASS_PAGE
                ? materialGlassPreviewCanvas
                : (screen == MATERIAL_PARAMS_PAGE ? materialPreviewCanvas : null);
        if (materialPreviewCanvas != null && materialPreviewCanvas != activeHost) {
            GlassDynamicLight.setPreviewHost(materialPreviewCanvas, false);
        }
        if (materialGlassPreviewCanvas != null && materialGlassPreviewCanvas != activeHost) {
            GlassDynamicLight.setPreviewHost(materialGlassPreviewCanvas, false);
        }
        boolean active = materialLightResumed && activeHost != null;
        if (active) {
            MaterialParams current = readMaterialSliders();
            MaterialParams.setActive(current);
            GlassDynamicLight.setPreviewHost(activeHost, true);
            GlassDynamicLight.setPaused(false);
            GlassDynamicLight.onMaterialParamsChanged(this, current);
            GlassDynamicLight.refreshDiurnal();
            activeHost.invalidate();
        } else {
            if (activeHost != null) {
                GlassDynamicLight.setPreviewHost(activeHost, false);
            }
            GlassDynamicLight.setPaused(true);
        }
    }

    private MaterialParams readMaterialSliders() {
        if (glassRefractionSlider == null) {
            return materialParams;
        }
        return new MaterialParams(
                sliderValue(glassRefractionSlider, 100),
                sliderValue(glassDispersionSlider, 100),
                sliderValue(glassBlurSlider, 100),
                sliderValue(glassSpecularSlider, 100),
                sliderValue(glassTintSlider, 100),
                sliderValue(solidAlphaSlider, MaterialParams.DEFAULT_SOLID_ALPHA),
                sliderValue(solidBrightnessSlider, MaterialParams.DEFAULT_SOLID_BRIGHTNESS),
                sliderValue(solidSaturationSlider, MaterialParams.DEFAULT_SOLID_SATURATION),
                sliderValue(solidBorderSlider, MaterialParams.DEFAULT_SOLID_BORDER),
                sliderValue(gradientOrnamentSlider, MaterialParams.DEFAULT_GRADIENT_ORNAMENT),
                sliderValue(gradientGlowSlider, MaterialParams.DEFAULT_GRADIENT_GLOW),
                sliderValue(gradientContrastSlider, MaterialParams.DEFAULT_GRADIENT_CONTRAST),
                glassGyroSwitch != null && glassGyroSwitch.isChecked() ? 1 : 0,
                sliderValue(glassGyroSensitivitySlider, MaterialParams.DEFAULT_GLASS_GYRO_SENSITIVITY),
                glassDiurnalSwitch != null && glassDiurnalSwitch.isChecked() ? 1 : 0,
                sliderValue(glassGrainSlider, MaterialParams.DEFAULT_GLASS_GRAIN),
                sliderValue(gradientSaturationSlider, MaterialParams.DEFAULT_GRADIENT_SATURATION)
        );
    }

    private void loadMaterialSliders(MaterialParams params) {
        if (glassRefractionSlider == null || params == null) {
            return;
        }
        boolean wasSyncing = syncing;
        syncing = true;
        setSliderValue(glassRefractionSlider, params.glassRefraction());
        setSliderValue(glassDispersionSlider, params.glassDispersion());
        setSliderValue(glassBlurSlider, params.glassBlur());
        setSliderValue(glassSpecularSlider, params.glassSpecular());
        setSliderValue(glassTintSlider, params.glassTint());
        setSliderValue(glassGrainSlider, params.glassGrain());
        setSliderValue(solidAlphaSlider, params.solidAlpha());
        setSliderValue(solidBrightnessSlider, params.solidBrightness());
        setSliderValue(solidSaturationSlider, params.solidSaturation());
        setSliderValue(solidBorderSlider, params.solidBorder());
        setSliderValue(gradientOrnamentSlider, params.gradientOrnament());
        setSliderValue(gradientGlowSlider, params.gradientGlow());
        setSliderValue(gradientContrastSlider, params.gradientContrast());
        setSliderValue(gradientSaturationSlider, params.gradientSaturation());
        if (glassGyroSwitch != null) {
            glassGyroSwitch.setChecked(params.isGlassGyroEnabled());
        }
        setSliderValue(glassGyroSensitivitySlider, params.glassGyroSensitivity());
        if (glassDiurnalSwitch != null) {
            glassDiurnalSwitch.setChecked(params.isGlassDiurnalLightEnabled());
        }
        syncing = wasSyncing;
        MaterialParams.setActive(params);
        GlassDynamicLight.onMaterialParamsChanged(this, params);
        updateMaterialDrawerSummaries();
        updateDependentSliderStates();
        invalidateMaterialPreviews();
    }

    private void applyGlassPreset(int refraction, int dispersion, int blur, int specular, int tint, int grain) {
        MaterialParams cur = readMaterialSliders();
        applyGlassPreset(refraction, dispersion, blur, specular, tint,
                cur.glassGyroEnabled(), cur.glassGyroSensitivity(), cur.glassDiurnalLight(), grain);
    }

    private void applyGlassPreset(int refraction, int dispersion, int blur, int specular, int tint,
            int gyroEnabled, int gyroSensitivity, int diurnalLight, int grain) {
        MaterialParams cur = readMaterialSliders();
        loadMaterialSliders(new MaterialParams(refraction, dispersion, blur, specular, tint,
                cur.solidAlpha(), cur.solidBrightness(), cur.solidSaturation(), cur.solidBorder(),
                cur.gradientOrnament(), cur.gradientGlow(), cur.gradientContrast(),
                gyroEnabled, gyroSensitivity, diurnalLight, grain, cur.gradientSaturation()));
        saveMaterialParams();
    }

    private void applySolidPreset(int alpha, int brightness, int saturation, int border) {
        MaterialParams cur = readMaterialSliders();
        loadMaterialSliders(new MaterialParams(cur.glassRefraction(), cur.glassDispersion(),
                cur.glassBlur(), cur.glassSpecular(), cur.glassTint(),
                alpha, brightness, saturation, border,
                cur.gradientOrnament(), cur.gradientGlow(), cur.gradientContrast(),
                cur.glassGyroEnabled(), cur.glassGyroSensitivity(), cur.glassDiurnalLight(),
                cur.glassGrain(), cur.gradientSaturation()));
        saveMaterialParams();
    }

    private void applyGradientPreset(int ornament, int glow, int contrast, int saturation) {
        MaterialParams cur = readMaterialSliders();
        loadMaterialSliders(new MaterialParams(cur.glassRefraction(), cur.glassDispersion(),
                cur.glassBlur(), cur.glassSpecular(), cur.glassTint(),
                cur.solidAlpha(), cur.solidBrightness(), cur.solidSaturation(), cur.solidBorder(),
                ornament, glow, contrast,
                cur.glassGyroEnabled(), cur.glassGyroSensitivity(), cur.glassDiurnalLight(),
                cur.glassGrain(), saturation));
        saveMaterialParams();
    }

    private void saveMaterialParams() {
        if (syncing || waiting || glassRefractionSlider == null) {
            return;
        }
        MaterialParams next = readMaterialSliders();
        materialParams = next;
        MaterialParams.setActive(next);
        GlassDynamicLight.onMaterialParamsChanged(this, next);
        sendControl(controlIntent().putExtra(MATERIAL_PARAMS, next.encode()), "正在保存材质参数…");
    }

    private TextView actionChip(String label, int bgColor, int textColor, Runnable onTap) {
        TextView chip = ui.text(label, 14, textColor);
        chip.setTypeface(null, Typeface.BOLD);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(ui.shape(bgColor, 14));
        chip.setOnClickListener(v -> onTap.run());
        return chip;
    }

    private LinearLayout.LayoutParams previewLayoutParams(int heightDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(heightDp));
        params.bottomMargin = dp(10);
        return params;
    }

    private FrameLayout previewFrame() {
        FrameLayout frame = new FrameLayout(this);
        float radius = ui.dpF(16);
        frame.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        frame.setClipToOutline(true);
        return frame;
    }

    private FrameLayout buildGeneralPreview() {
        FrameLayout frame = previewFrame();
        generalPreviewLayer = new ImageView(this);
        generalPreviewLayer.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(generalPreviewLayer, new FrameLayout.LayoutParams(-1, -1));

        View overlay = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                float w = getWidth();
                float h = getHeight();
                float pad = ui.dpF(12);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x52ffffff);
                rect.set(pad, pad, pad + w * 0.34f, pad + ui.dpF(12));
                canvas.drawRoundRect(rect, ui.dpF(6), ui.dpF(6), paint);

                paint.setColor(0x36ffffff);
                rect.set(pad, pad + ui.dpF(22), w - pad, pad + ui.dpF(56));
                canvas.drawRoundRect(rect, ui.dpF(12), ui.dpF(12), paint);
                rect.set(pad, pad + ui.dpF(64), w - pad, h - pad);
                canvas.drawRoundRect(rect, ui.dpF(12), ui.dpF(12), paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ui.dpF(1));
                paint.setColor(0x58ffffff);
                rect.set(ui.dpF(0.5f), ui.dpF(0.5f), w - ui.dpF(0.5f), h - ui.dpF(0.5f));
                canvas.drawRoundRect(rect, ui.dpF(16), ui.dpF(16), paint);
            }
        };
        frame.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(previewBadge("通用页面效果"), badgeLayoutParams());
        return frame;
    }

    private FrameLayout buildShadePreview() {
        FrameLayout frame = previewFrame();
        shadePreviewUnderlying = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                float w = getWidth();
                float h = getHeight();
                boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(dark ? 0xff1b2134 : 0xffeef2fb);
                canvas.drawRect(0, 0, w, h, paint);

                float pad = ui.dpF(12);
                float iconSize = ui.dpF(36);
                float gap = (w - pad * 2 - iconSize * 4) / 3f;
                int[] iconColors = {0xff4c7cf3, 0xff2eb88a, 0xffef7a55, 0xff9d6af2};
                float iconTop = ui.dpF(20);
                for (int i = 0; i < 4; i++) {
                    float left = pad + i * (iconSize + gap);
                    paint.setColor(iconColors[i]);
                    rect.set(left, iconTop, left + iconSize, iconTop + iconSize);
                    canvas.drawRoundRect(rect, ui.dpF(10), ui.dpF(10), paint);
                    paint.setColor(dark ? 0xffd5dcf2 : 0xff2b3145);
                    rect.set(left + ui.dpF(4), iconTop + iconSize + ui.dpF(6),
                            left + iconSize - ui.dpF(4), iconTop + iconSize + ui.dpF(12));
                    canvas.drawRoundRect(rect, ui.dpF(3), ui.dpF(3), paint);
                }

                float cardTop = iconTop + iconSize + ui.dpF(22);
                paint.setColor(dark ? 0xff2a324b : 0xffffffff);
                rect.set(pad, cardTop, w - pad, h - ui.dpF(14));
                canvas.drawRoundRect(rect, ui.dpF(12), ui.dpF(12), paint);

                paint.setColor(dark ? 0xffa6b3d6 : 0xff5a6687);
                rect.set(pad + ui.dpF(12), cardTop + ui.dpF(12), w * 0.58f, cardTop + ui.dpF(21));
                canvas.drawRoundRect(rect, ui.dpF(4), ui.dpF(4), paint);
                paint.setColor(dark ? 0xff6f7c9e : 0xff9aa5c2);
                rect.set(pad + ui.dpF(12), cardTop + ui.dpF(29), w - pad - ui.dpF(16), cardTop + ui.dpF(37));
                canvas.drawRoundRect(rect, ui.dpF(4), ui.dpF(4), paint);
            }
        };
        frame.addView(shadePreviewUnderlying, new FrameLayout.LayoutParams(-1, -1));

        shadePreviewLayer = new ImageView(this);
        shadePreviewLayer.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(shadePreviewLayer, new FrameLayout.LayoutParams(-1, -1));

        View shadeOverlay = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();

            @Override
            protected void onDraw(Canvas canvas) {
                float w = getWidth();
                float h = getHeight();
                float pad = ui.dpF(12);
                float half = (w - pad * 3) / 2f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x52ffffff);
                rect.set(pad, ui.dpF(14), pad + half, ui.dpF(48));
                canvas.drawRoundRect(rect, ui.dpF(14), ui.dpF(14), paint);
                rect.set(pad * 2 + half, ui.dpF(14), w - pad, ui.dpF(48));
                canvas.drawRoundRect(rect, ui.dpF(14), ui.dpF(14), paint);

                paint.setColor(0x40ffffff);
                rect.set(pad, ui.dpF(56), w - pad, ui.dpF(92));
                canvas.drawRoundRect(rect, ui.dpF(14), ui.dpF(14), paint);
                rect.set(pad, ui.dpF(100), w - pad, h - ui.dpF(12));
                canvas.drawRoundRect(rect, ui.dpF(14), ui.dpF(14), paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ui.dpF(1));
                paint.setColor(0x60ffffff);
                rect.set(ui.dpF(0.5f), ui.dpF(0.5f), w - ui.dpF(0.5f), h - ui.dpF(0.5f));
                canvas.drawRoundRect(rect, ui.dpF(16), ui.dpF(16), paint);
            }
        };
        frame.addView(shadeOverlay, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(previewBadge("通知、控制中心、电源与全局音量"), badgeLayoutParams());
        return frame;
    }

    private TextView previewBadge(String label) {
        TextView badge = ui.text(label, 11, Color.WHITE);
        badge.setBackground(ui.shape(0x78000000, 10));
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        return badge;
    }

    private FrameLayout.LayoutParams badgeLayoutParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.BOTTOM);
        lp.rightMargin = dp(8);
        lp.bottomMargin = dp(8);
        return lp;
    }

    private LinearLayout sliderRow(LinearLayout group) {
        LinearLayout row = ui.horizontal();
        row.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(2);
        params.bottomMargin = dp(6);
        group.addView(row, params);
        return row;
    }

    private void saveBackgroundParams() {
        if (syncing || waiting || layerBlurSlider == null) {
            return;
        }
        requestSurfaces(surfaces.withParams(new SurfaceOptions.BackgroundParams(
                transparencySlider.getProgress(),
                layerBlurSlider.getProgress(),
                backdropBlurSlider.getProgress(),
                brightnessSlider.getProgress(),
                contrastSlider.getProgress(),
                saturationSlider.getProgress(),
                surfaces.params().blurRadius())));
    }

    private SeekBar backgroundSlider(LinearLayout row, String name, int max, String unit, boolean endColumn) {
        LinearLayout column = ui.column();
        LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, -2, 1f);
        if (endColumn) {
            colParams.leftMargin = dp(12);
        }
        row.addView(column, colParams);

        LinearLayout header = ui.horizontal();
        TextView label = ui.text(name, 13, ui.primary);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView value = ui.text("0" + unit, 13, ui.secondary);
        header.addView(value, new LinearLayout.LayoutParams(-2, -2));
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        SeekBar slider = new SeekBar(this);
        slider.setMax(max);
        slider.setContentDescription(name);
        ui.styleSliderColors(slider);
        int pad = dp(8);
        slider.setPadding(pad, dp(2), pad, dp(2));
        slider.setThumbOffset(pad);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(progress + unit);
                updateDependentSliderStates();
                updateBackgroundPreviews();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                saveBackgroundParams();
            }
        });
        slider.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if ((l != ol || t != ot || r != or || b != ob) && r - l > 0 && b - t > 0) {
                v.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                        new Rect(0, 0, r - l, b - t)));
            }
        });
        column.addView(slider, new LinearLayout.LayoutParams(-1, dp(34)));
        controls.add(slider);
        styledSliders.add(slider);
        return slider;
    }

    private void loadBackgroundSliders(SurfaceOptions.BackgroundParams params) {
        if (layerBlurSlider == null || params == null) {
            return;
        }
        boolean wasSyncing = syncing;
        syncing = true;
        layerBlurSlider.setProgress(params.layerBlur());
        brightnessSlider.setProgress(params.brightness());
        contrastSlider.setProgress(params.contrast());
        saturationSlider.setProgress(params.saturation());
        transparencySlider.setProgress(params.transparency());
        backdropBlurSlider.setProgress(params.backdropBlur());
        syncing = wasSyncing;
        updateDependentSliderStates();
        updateBackgroundPreviews();
    }

    private void updateBackgroundPreviews() {
        if (generalPreviewLayer == null || shadePreviewLayer == null || shadePreviewUnderlying == null
                || layerBlurSlider == null) {
            return;
        }
        int layerBlur = layerBlurSlider.getProgress();
        int transparency = transparencySlider.getProgress();
        int backdropBlur = backdropBlurSlider.getProgress();

        float layerRadius = ui.dpF(LockWallpaper.MAX_LAYER_BLUR_DP * layerBlur / 100f);
        RenderEffect layerEffect = layerRadius > 0.5f
                ? RenderEffect.createBlurEffect(layerRadius, layerRadius, Shader.TileMode.CLAMP) : null;

        boolean colorMode = surfaces != null && surfaces.background() == SurfaceOptions.COLOR;
        boolean defaultMode = surfaces != null && surfaces.background() == SurfaceOptions.DEFAULT;
        if (colorMode) {
            int base = resolveThemeColor();
            int solid = LockWallpaper.resolvePageColor(base, true, ui.dark);
            ColorMatrixColorFilter filter = previewBackgroundFilter(true, false);
            applyColorPreview(generalPreviewLayer, solid, filter);
            applyColorPreview(shadePreviewLayer, solid, filter);
        } else if (defaultMode) {
            int solid = ui.dark ? 0xff16181f : 0xfff3f5f8;
            applyColorPreview(generalPreviewLayer, solid, null);
            applyColorPreview(shadePreviewLayer, solid, null);
        } else {
            Bitmap wallpaper = loadPreviewWallpaper();
            ColorMatrixColorFilter wallpaperFilter = previewBackgroundFilter(false, false);
            applyBitmapPreview(generalPreviewLayer, wallpaper, wallpaperFilter, layerEffect);
            applyBitmapPreview(shadePreviewLayer, wallpaper, wallpaperFilter, layerEffect);
        }

        shadePreviewLayer.setAlpha((100 - transparency) / 100f);
        float backdropRadius = ui.dpF(20f * backdropBlur / 100f);
        shadePreviewUnderlying.setRenderEffect(backdropRadius > 0.5f
                ? RenderEffect.createBlurEffect(backdropRadius, backdropRadius, Shader.TileMode.CLAMP) : null);
        updateBackgroundDrawerSummaries();
        invalidateMaterialPreviews();
    }

    private int previewSolidColor(MaterialParams params, int accent, boolean preset) {
        boolean dark = !preset && notificationDarkSolid != null && notificationDarkSolid.isChecked();
        int base = dark ? ThemeColors.apply(ui.dark ? 0xff1e2a3d : 0xff2b4368, accent) : accent;
        return params.applySolidArgb(base, dark ? 0xea : 255);
    }

    private void drawPreviewBackdrop(Canvas canvas, int w, int h, Bitmap wallpaper, Paint paint,
            RectF dest, boolean solid, int color, boolean preset) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(solid ? color : Color.WHITE);
        paint.setColorFilter(previewBackgroundFilter(solid, preset));
        try {
            if (solid) {
                canvas.drawRect(0, 0, w, h, paint);
            } else if (wallpaper != null && !wallpaper.isRecycled()) {
                float scale = Math.max((float) w / wallpaper.getWidth(), (float) h / wallpaper.getHeight());
                float dw = wallpaper.getWidth() * scale;
                float dh = wallpaper.getHeight() * scale;
                dest.set((w - dw) * .5f, (h - dh) * .5f, (w + dw) * .5f, (h + dh) * .5f);
                canvas.drawBitmap(wallpaper, null, dest, paint);
            } else {
                paint.setShader(new LinearGradient(0, 0, w, h,
                        new int[]{0xff1e3a8a, 0xff6d28d9, 0xffbe185d}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
            }
        } finally {
            paint.setShader(null);
            paint.setColorFilter(null);
        }
    }

    private ColorMatrixColorFilter previewBackgroundFilter(boolean solid, boolean preset) {
        SurfaceOptions.BackgroundParams params = !preset && surfaces != null
                ? surfaces.params() : SurfaceOptions.BackgroundParams.STANDARD;
        int brightness = !preset && brightnessSlider != null ? brightnessSlider.getProgress() : params.brightness();
        int contrast = !preset && contrastSlider != null ? contrastSlider.getProgress() : params.contrast();
        int saturation = !preset && saturationSlider != null ? saturationSlider.getProgress() : params.saturation();
        int dim = WallpaperDim.filterDim(solid, previewWallpaperContrastDim, ui.dark);
        if (previewBackdropFilter == null
                || previewFilterBrightness != brightness
                || previewFilterContrast != contrast
                || previewFilterSaturation != saturation
                || previewFilterDim != dim) {
            previewFilterBrightness = brightness;
            previewFilterContrast = contrast;
            previewFilterSaturation = saturation;
            previewFilterDim = dim;
            previewBackdropFilter = new ColorMatrixColorFilter(
                    LockWallpaper.buildColorMatrix(brightness, contrast, saturation, dim));
        }
        return previewBackdropFilter;
    }

    private static void applyColorPreview(ImageView target, int solid, ColorMatrixColorFilter filter) {
        target.setRenderEffect(null);
        target.setImageDrawable(new ColorDrawable(solid));
        target.setColorFilter(filter);
    }

    private static void applyBitmapPreview(ImageView target, Bitmap bitmap, ColorMatrixColorFilter filter,
            RenderEffect effect) {
        target.setImageBitmap(bitmap);
        target.setColorFilter(filter);
        target.setRenderEffect(effect);
    }

    private int currentWallpaperVariant() {
        int count = LockWallpaper.PREVIEW_ASSETS.length;
        int variant = 1;
        try {
            variant = Settings.Global.getInt(getContentResolver(), LockWallpaper.MIRROR, 1);
        } catch (RuntimeException ignored) {
        }
        return LockWallpaper.effectiveLockVariant(variant < 0 || variant >= count ? 1 : variant,
                currentPortraitVariant(), ThemePreferences.readChibiWallpaperEnabled(this));
    }

    private int currentPortraitVariant() {
        int variant = 0;
        try {
            variant = Settings.Global.getInt(getContentResolver(), LockWallpaper.PORTRAIT_MIRROR, 0);
        } catch (RuntimeException ignored) {
        }
        return (variant < 0 || variant > 2) ? 0 : variant;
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

    private Bitmap loadUiBackgroundWallpaper() {
        int desktopMode = ThemePreferences.readDesktopBgMode(this);
        int desktopPreset = ThemePreferences.readDesktopBgPreset(this);
        String desktopCustomId = ThemePreferences.readDesktopBgCustomId(this);
        int variant = currentWallpaperVariant();
        boolean showPhone = ThemePreferences.readPhoneArt(this);
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        boolean chibiEnabled = ThemePreferences.readChibiWallpaperEnabled(this);
        boolean chibiFollow = variant == 3 && chibiEnabled && ThemePreferences.readChibiWallpaperFollow(this);
        int pVariant = (chibiFollow || (variant == 3 && !chibiEnabled) || desktopMode == SurfaceOptions.LOCK)
                ? currentPortraitVariant() : -1;
        Rect display = resolveFullDisplayBounds();
        int targetW = display.width();
        int targetH = display.height();
        if (uiBgWallpaper != null && !uiBgWallpaper.isRecycled()
                && uiBgWallpaperDesktopMode == desktopMode
                && uiBgWallpaperDesktopPreset == desktopPreset
                && desktopCustomId.equals(uiBgWallpaperDesktopCustomId)
                && uiBgWallpaperVariant == variant
                && uiBgWallpaperPhoneArt == showPhone
                && uiBgWallpaperLandscape == landscape
                && uiBgWallpaperChibiEnabled == chibiEnabled
                && uiBgWallpaperChibiFollow == chibiFollow
                && uiBgWallpaperPortraitVariant == pVariant
                && uiBgWallpaperTargetW == targetW
                && uiBgWallpaperTargetH == targetH) {
            return uiBgWallpaper;
        }
        Bitmap decoded = null;
        if (desktopMode == SurfaceOptions.CUSTOM && !desktopCustomId.isEmpty()) {
            decoded = CustomWallpaperStore.decodeBitmap(this, desktopCustomId);
        }
        if (decoded == null && desktopMode == SurfaceOptions.PRESET) {
            decoded = CustomWallpaperStore.decodePreset(this, desktopPreset, landscape, showPhone);
        }
        if (decoded == null && chibiFollow && (pVariant == 1 || pVariant == 2)) {
            decoded = ChibiWallpaperFollow.build(this, pVariant, landscape, showPhone);
        }
        int resolvedVariant = desktopMode == SurfaceOptions.PRESET
                ? Math.max(0, Math.min(LockWallpaper.IMAGES.length - 1, desktopPreset))
                : (desktopMode == SurfaceOptions.LOCK
                        ? ((pVariant >= 0 && pVariant < 3) ? pVariant : 0)
                        : LockWallpaper.effectiveLockVariant(variant, pVariant, chibiEnabled));
        if (decoded == null && landscape) {
            decoded = CustomWallpaperStore.decodePreset(this, resolvedVariant, true, showPhone);
        }
        if (decoded == null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            options.inScaled = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            if (showPhone) {
                File archive = LockWallpaper.archive();
                if (archive.isFile() && archive.canRead()) {
                    try (ZipFile zip = new ZipFile(archive)) {
                        ZipEntry entry = zip.getEntry(LockWallpaper.IMAGES[resolvedVariant]);
                        if (entry != null) {
                            try (InputStream stream = zip.getInputStream(entry)) {
                                decoded = BitmapFactory.decodeStream(stream, null, options);
                            }
                        }
                    } catch (IOException | RuntimeException ignored) {
                    }
                }
            }
            if (decoded == null) {
                try (InputStream stream = getAssets().open(LockWallpaper.PORTRAIT_NO_PHONE[resolvedVariant])) {
                    decoded = BitmapFactory.decodeStream(stream, null, options);
                } catch (IOException ignored) {
                }
            }
        }
        if (decoded != null && !decoded.isRecycled()) {
            Bitmap prepared = scaleToDisplayCrisp(decoded, targetW, targetH);
            if (prepared != decoded && decoded != previewWallpaper) {
                decoded.recycle();
            }
            uiBgWallpaper = prepared;
            uiBgWallpaperDesktopMode = desktopMode;
            uiBgWallpaperDesktopPreset = desktopPreset;
            uiBgWallpaperDesktopCustomId = desktopCustomId;
            uiBgWallpaperVariant = variant;
            uiBgWallpaperPhoneArt = showPhone;
            uiBgWallpaperLandscape = landscape;
            uiBgWallpaperChibiEnabled = chibiEnabled;
            uiBgWallpaperChibiFollow = chibiFollow;
            uiBgWallpaperPortraitVariant = pVariant;
            uiBgWallpaperTargetW = targetW;
            uiBgWallpaperTargetH = targetH;
        }
        return uiBgWallpaper;
    }

    private final class IconPreview extends LinearLayout {
        private final TextView themeBadge;
        private final TextView summary;
        private final LinearLayout samples;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF destination = new RectF();
        private final Bitmap[] rawSampleBitmaps = new Bitmap[3];
        private final String[] samplePackages = new String[3];
        private String iconRules = "";
        private final Drawable[] rawSampleDrawables = new Drawable[3];
        private final Bitmap[] renderedBitmaps = new Bitmap[3];
        private final String[] sampleLabels = {"原生适配", "带底图标", "无底画作"};
        private final List<ResolveInfo> withBgPool = new ArrayList<>();
        private final List<ResolveInfo> pictorialPool = new ArrayList<>();
        private final int[] thirdPartyIndices = {0, 0};
        private GlobalIconStyle.PreviewAssets themeAssets;
        private int style;
        private int radiusDelta;
        private float exposure;
        private float crop = 1.0f;
        private float scale = 1.0f;
        private boolean removeBg;
        private int tintMode;
        private int glossStrength = ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT;
        private int gradientStrength = ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT;
        private int gradientHue = ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT;

        IconPreview() {
            super(ControlActivity.this);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline outline) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22));
                }
            });
            loadRealSamples();
            FrameLayout stage = new FrameLayout(ControlActivity.this);
            samples = ui.horizontal();
            for (int i = 0; i < 3; i++) {
                SampleIcon sampleView = new SampleIcon(i);
                if (i >= 1) {
                    final int slotIndex = i;
                    sampleView.setOnClickListener(v -> cycleThirdPartySample(slotIndex));
                }
                samples.addView(sampleView, new LinearLayout.LayoutParams(0, dp(132), 1));
            }
            stage.addView(samples, new FrameLayout.LayoutParams(-1, -2));
            themeBadge = previewBadge("");
            themeBadge.setSingleLine(true);
            themeBadge.setEllipsize(TextUtils.TruncateAt.END);
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP);
            badgeLp.leftMargin = dp(10);
            badgeLp.rightMargin = dp(10);
            badgeLp.topMargin = dp(10);
            stage.addView(themeBadge, badgeLp);
            addView(stage, new LinearLayout.LayoutParams(-1, -2));
            summary = ui.text("", 12, Color.WHITE);
            summary.setGravity(Gravity.CENTER);
            summary.setPadding(dp(8), dp(9), dp(8), dp(9));
            summary.setBackgroundColor(0x990b1326);
            addView(summary, new LinearLayout.LayoutParams(-1, -2));
        }

        private void loadRealSamples() {
            themeAssets = GlobalIconStyle.loadPreviewAssets(ControlActivity.this);
            PackageManager pm = getPackageManager();
            int iconPx = dp(72);
            if (themeAssets != null && themeAssets.rawSystemIcon != null) {
                rawSampleBitmaps[0] = themeAssets.rawSystemIcon;
                sampleLabels[0] = themeAssets.systemIconLabel != null ? themeAssets.systemIconLabel : "系统应用";
            } else {
                String[] preferredSystem = {
                        "com.coloros.weather2", "com.heytap.weather", "com.android.settings",
                        "com.android.mms", "com.android.contacts"
                };
                for (String pkg : preferredSystem) {
                    try {
                        ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                        rawSampleBitmaps[0] = drawableToBitmap(pm.getApplicationIcon(ai), iconPx);
                        sampleLabels[0] = shortLabel(pm.getApplicationLabel(ai), "系统应用");
                        break;
                    } catch (Throwable ignored) {
                    }
                }
            }
            try {
                Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
                String selfPkg = getPackageName();
                java.util.Set<String> adaptedNames = GlobalIconStyle.loadAdaptedThemeIconNames(ControlActivity.this);
                withBgPool.clear();
                pictorialPool.clear();
                List<ResolveInfo> unadaptedThirdParty = new ArrayList<>();
                for (ResolveInfo info : resolved) {
                    if (info.activityInfo == null || info.activityInfo.applicationInfo == null) continue;
                    ApplicationInfo ai = info.activityInfo.applicationInfo;
                    String pkg = ai.packageName;
                    if (pkg == null || pkg.equals(selfPkg)) continue;
                    if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                    if (!GlobalIconStyle.isAdaptedThemeTarget(adaptedNames, pkg, info.activityInfo.name)) {
                        unadaptedThirdParty.add(info);

                    }
                }
                List<ResolveInfo> scanOrder = new ArrayList<>(unadaptedThirdParty);

                List<ResolveInfo> scoredPicInfos = new ArrayList<>();
                List<Float> scoredPicVals = new ArrayList<>();
                List<ResolveInfo> lowScoreNonRemovable = new ArrayList<>();
                int scanned = 0;
                for (ResolveInfo info : scanOrder) {
                    if (scanned >= 72 && withBgPool.size() >= 8 && scoredPicInfos.size() >= 8) break;
                    scanned++;
                    Drawable raw = loadRawAppIcon(pm, info);
                    Bitmap probe = drawableToBitmap(raw, 96);
                    boolean removable = GlobalIconStyle.canRemoveThirdPartyBackground(probe, raw);
                    if (removable) {
                        if (withBgPool.size() < 12) withBgPool.add(info);
                    } else {
                        float picScore = GlobalIconStyle.scorePictorialIcon(probe);
                        if (picScore > 0f) {
                            int pos = 0;
                            while (pos < scoredPicVals.size() && scoredPicVals.get(pos) >= picScore) {
                                pos++;
                            }
                            scoredPicInfos.add(pos, info);
                            scoredPicVals.add(pos, picScore);
                        } else if (lowScoreNonRemovable.size() < 12) {
                            lowScoreNonRemovable.add(info);
                        }
                    }
                    if (probe != null && !probe.isRecycled()) probe.recycle();
                }
                for (int i = 0; i < Math.min(12, scoredPicInfos.size()); i++) {
                    pictorialPool.add(scoredPicInfos.get(i));
                }
                if (pictorialPool.isEmpty()) {
                    pictorialPool.addAll(lowScoreNonRemovable);
                }
                if (withBgPool.isEmpty() && !pictorialPool.isEmpty()) {
                    withBgPool.addAll(pictorialPool);
                }
                if (pictorialPool.isEmpty() && !withBgPool.isEmpty()) {
                    pictorialPool.addAll(withBgPool);
                }
                if (withBgPool.isEmpty()) {
                    for (ResolveInfo info : resolved) {
                        if (info.activityInfo == null || info.activityInfo.applicationInfo == null) continue;
                        String pkg = info.activityInfo.applicationInfo.packageName;
                        if (pkg != null && !pkg.equals(selfPkg)) {
                            withBgPool.add(info);
                            pictorialPool.add(info);
                            if (withBgPool.size() >= 4) break;
                        }
                    }
                }
                thirdPartyIndices[0] = 0;
                thirdPartyIndices[1] = 0;
                applyThirdPartySlot(1, thirdPartyIndices[0]);
                applyThirdPartySlot(2, thirdPartyIndices[1]);
            } catch (Throwable ignored) {
            }
        }

        private List<ResolveInfo> poolForSlot(int slot) {
            return slot == 1 ? withBgPool : pictorialPool;
        }

        private void applyThirdPartySlot(int slot, int poolIdx) {
            List<ResolveInfo> pool = poolForSlot(slot);
            if (pool.isEmpty() || slot < 1 || slot > 2) return;
            int idx = ((poolIdx % pool.size()) + pool.size()) % pool.size();
            ResolveInfo info = pool.get(idx);
            PackageManager pm = getPackageManager();
            Drawable raw = loadRawAppIcon(pm, info);
            samplePackages[slot] = info.activityInfo.packageName;
            rawSampleDrawables[slot] = raw;
            rawSampleBitmaps[slot] = drawableToBitmap(raw, dp(72));
            sampleLabels[slot] = shortLabel(info.loadLabel(pm), slot == 1 ? "带底图标" : "无底画作");
        }

        private boolean matchesEffect(String pkg, Drawable raw, int bit) {
            if ((IconMatte.effectMask(iconRules, pkg, tintMode) & bit) == 0) return false;
            return IconMatte.hasExplicitEffect(iconRules, pkg)
                    || GlobalIconStyle.canExtract(raw, IconMatte.mode(iconRules, pkg));
        }

        private void showEffect(int bit) {
            for (int i = 1; i <= 2; i++) {
                if (matchesEffect(samplePackages[i], rawSampleDrawables[i], bit)) return;
            }
            PackageManager pm = getPackageManager();
            for (String rule : iconRules.split(",")) {
                int sep = rule.indexOf('=');
                if (sep < 1) continue;
                String pkg = rule.substring(0, sep);
                if ((IconMatte.effectMask(iconRules, pkg, 0) & bit) == 0) continue;
                Intent launch = pm.getLaunchIntentForPackage(pkg);
                ResolveInfo info = launch == null ? null : pm.resolveActivity(launch, 0);
                if (info != null && info.activityInfo != null) {
                    pinSample(pkg, info.loadLabel(pm), loadRawAppIcon(pm, info));
                    return;
                }
            }
            for (ResolveInfo info : withBgPool) {
                String pkg = info.activityInfo.packageName;
                Drawable raw = loadRawAppIcon(pm, info);
                if (matchesEffect(pkg, raw, bit)) {
                    pinSample(pkg, info.loadLabel(pm), raw);
                    return;
                }
            }
        }

        private void pinSample(String pkg, CharSequence label, Drawable raw) {
            samplePackages[1] = pkg;
            rawSampleDrawables[1] = raw;
            rawSampleBitmaps[1] = drawableToBitmap(raw, dp(72));
            sampleLabels[1] = shortLabel(label, pkg);
            renderAndRefreshSummary();
        }

        private void cycleThirdPartySample(int slot) {
            List<ResolveInfo> pool = poolForSlot(slot);
            if (pool.size() <= 1 || slot < 1 || slot > 2) return;
            int idxPos = slot - 1;
            int next = (thirdPartyIndices[idxPos] + 1) % pool.size();
            thirdPartyIndices[idxPos] = next;
            applyThirdPartySlot(slot, next);
            rebuildRenderedBitmaps();
            for (int i = 0; i < samples.getChildCount(); i++) samples.getChildAt(i).invalidate();
        }

        private Drawable loadRawAppIcon(PackageManager pm, ResolveInfo info) {
            try {
                ApplicationInfo ai = info.activityInfo.applicationInfo;
                int iconRes = info.activityInfo.icon != 0 ? info.activityInfo.icon : ai.icon;
                if (iconRes != 0) {
                    Drawable raw = pm.getResourcesForApplication(ai).getDrawable(iconRes, null);
                    if (raw != null) {
                        return raw;
                    }
                }
            } catch (Throwable ignored) {
            }
            return info.loadIcon(pm);
        }

        private Bitmap drawableToBitmap(Drawable drawable, int size) {
            if (drawable == null || size <= 0) return null;
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            drawable.setBounds(0, 0, size, size);
            drawable.draw(c);
            return bmp;
        }

        private String shortLabel(CharSequence raw, String fallback) {
            String s = raw == null ? "" : raw.toString().trim();
            if (s.isEmpty()) return fallback;
            return s.length() > 5 ? s.substring(0, 5) + "…" : s;
        }

        private void rebuildRenderedBitmaps() {
            IconPackPolicy.Profile pack = GlobalIconStyle.currentIconPackProfile(ControlActivity.this);
            if (themeAssets == null || !pack.fingerprint.equals(themeAssets.packFingerprint)) {
                loadRealSamples();
            }
            for (int i = 0; i < 3; i++) {
                if (renderedBitmaps[i] != null && renderedBitmaps[i] != rawSampleBitmaps[i]
                        && !renderedBitmaps[i].isRecycled()) {
                    renderedBitmaps[i].recycle();
                }
                renderedBitmaps[i] = null;
            }
            if (!pack.supportsZipStyle()) {
                renderedBitmaps[0] = rawSampleBitmaps[0];
                renderedBitmaps[1] = rawSampleBitmaps[1];
                renderedBitmaps[2] = rawSampleBitmaps[2];
                return;
            }
            int adaptedTintMask = removeBg ? tintMode : ThemePreferences.THIRD_PARTY_ICON_TINT_OFF;
            Bitmap sysRendered = GlobalIconStyle.renderPreviewSystemIcon(
                    ControlActivity.this, themeAssets, rawSampleBitmaps[0], style,
                    adaptedTintMask, glossStrength, gradientStrength, gradientHue);
            renderedBitmaps[0] = sysRendered != null ? sysRendered : rawSampleBitmaps[0];
            for (int i = 1; i < 3; i++) {
                String pkg = samplePackages[i];
                Bitmap thirdRendered = GlobalIconStyle.renderPreviewThirdPartyIcon(
                        ControlActivity.this, themeAssets, rawSampleBitmaps[i], rawSampleDrawables[i],
                        style, radiusDelta, crop, scale, removeBg,
                        IconMatte.mode(iconRules, pkg),
                        IconMatte.effectMask(iconRules, pkg, tintMode),
                        IconMatte.hasExplicitEffect(iconRules, pkg),
                        glossStrength, gradientStrength, gradientHue);
                renderedBitmaps[i] = thirdRendered != null ? thirdRendered : rawSampleBitmaps[i];
            }
        }

        void updateFromSliders() {
            if (thirdPartyIconRadiusSlider == null) return;
            radiusDelta = sliderValue(thirdPartyIconRadiusSlider, radiusDelta);
            crop = sliderValue(thirdPartyIconCropSlider, Math.round(crop * 100f)) / 100f;
            scale = sliderValue(thirdPartyIconScaleSlider, Math.round(scale * 100f)) / 100f;
            glossStrength = sliderValue(thirdPartyIconGlossSlider, glossStrength);
            gradientStrength = sliderValue(thirdPartyIconGradientSlider, gradientStrength);
            gradientHue = sliderValue(thirdPartyIconHueSlider, gradientHue);
            renderAndRefreshSummary();
        }

        void update(Intent pending) {
            style = ThemePreferences.readIconStyle(ControlActivity.this);
            radiusDelta = ThemePreferences.readThirdPartyIconRadius(ControlActivity.this);
            crop = ThemePreferences.readThirdPartyIconCrop(ControlActivity.this);
            scale = ThemePreferences.readThirdPartyIconScale(ControlActivity.this);
            iconRules = pending != null && pending.hasExtra(ICON_RULES)
                    ? pending.getStringExtra(ICON_RULES) : ThemePreferences.iconRules(ControlActivity.this);
            removeBg = ThemePreferences.readThirdPartyIconRemoveBg(ControlActivity.this);
            tintMode = ThemePreferences.readThirdPartyIconTint(ControlActivity.this);
            glossStrength = ThemePreferences.readThirdPartyIconGlossStrength(ControlActivity.this);
            gradientStrength = ThemePreferences.readThirdPartyIconGradientStrength(ControlActivity.this);
            gradientHue = ThemePreferences.readThirdPartyIconGradientHue(ControlActivity.this);
            if (pending != null) {
                style = pending.getIntExtra(ICON_STYLE, style);
                radiusDelta = pending.getIntExtra(THIRD_PARTY_ICON_RADIUS, radiusDelta);
                crop = pending.getFloatExtra(THIRD_PARTY_ICON_CROP, crop);
                scale = pending.getFloatExtra(THIRD_PARTY_ICON_SCALE, scale);
                removeBg = pending.getBooleanExtra(THIRD_PARTY_ICON_REMOVE_BG, removeBg);
                tintMode = pending.getIntExtra(THIRD_PARTY_ICON_TINT, tintMode);
                glossStrength = pending.getIntExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH, glossStrength);
                gradientStrength = pending.getIntExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH, gradientStrength);
                gradientHue = pending.getIntExtra(THIRD_PARTY_ICON_GRADIENT_HUE, gradientHue);
                if (pending.hasExtra(ICON_STYLE) && iconStyleSelector != null
                        && GlobalIconStyle.currentIconPackProfile(ControlActivity.this).supportsZipStyle()) {
                    iconStyleSelector.value.setText(ICON_STYLE_CHOICES[Math.max(0,
                            Math.min(ICON_STYLE_CHOICES.length - 1, style))]);
                }
            }
            renderAndRefreshSummary();
        }

        private String resolveIconPackBadgeText(IconPackPolicy.Profile pack) {
            if (pack == null) {
                return ThemePreferences.readCurrentThemeName(ControlActivity.this);
            }
            switch (pack.type) {
                case CUSTOM_FULL_MASK:
                    return ThemePreferences.readCurrentThemeName(ControlActivity.this);
                case THEME_FULL_MASK:
                    return "第三方主题图标包";
                case THEME_FRAMELESS:
                    return "无统一底板/蒙版图标包";
                case SYSTEM_DEFAULT:
                    return "系统图标样式";
                case EXTERNAL_APK:
                    String pkg = pack.externalPackName;
                    if (pkg != null && !pkg.isEmpty()) {
                        try {
                            PackageManager pm = ControlActivity.this.getPackageManager();
                            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                            CharSequence label = pm.getApplicationLabel(ai);
                            String trimmed = label == null ? "" : label.toString().trim();
                            if (!trimmed.isEmpty()) {
                                return trimmed;
                            }
                        } catch (Throwable ignored) {
                        }
                        return pkg;
                    }
                    return "外部图标包";
                default:
                    return ThemePreferences.readCurrentThemeName(ControlActivity.this);
            }
        }

        private void renderAndRefreshSummary() {
            exposure = IconMatte.fillRatio(radiusDelta, 1f);
            rebuildRenderedBitmaps();
            IconPackPolicy.Profile pack = GlobalIconStyle.currentIconPackProfile(ControlActivity.this);
            themeBadge.setText(resolveIconPackBadgeText(pack));
            String adaptPrefix = pack.type == IconPackPolicy.IconPackType.THEME_FULL_MASK ? "通用适配 · " : "";
            if (pack.supportsThirdPartyMatte()) {
                if (removeBg) {
                    summary.setText(adaptPrefix + ICON_STYLE_CHOICES[style] + " · 显示 " + Math.round(exposure * 100) + "%"
                            + " · 裁剪 " + Math.round(crop * 100f) + "% · 缩放 " + Math.round(scale * 100f) + "%");
                } else {
                    summary.setText(adaptPrefix + ICON_STYLE_CHOICES[style] + " · 第三方图标使用原始样式");
                }
            } else {
                summary.setText(!pack.supportsZipStyle()
                        ? pack.shortLabel()
                        : ("样式：" + ICON_STYLE_CHOICES[style] + " · 当前图标包无第三方遮罩"));
            }
            invalidate();
            for (int i = 0; i < samples.getChildCount(); i++) samples.getChildAt(i).invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            drawSky(canvas, loadPreviewWallpaper());
        }

        private void drawSky(Canvas canvas, Bitmap image) {
            int w = getWidth(), h = getHeight();
            if (image != null && !image.isRecycled()) {
                float zoom = Math.max((float) w / image.getWidth(), (float) h / image.getHeight());
                float x = (w - image.getWidth() * zoom) / 2, y = (h - image.getHeight() * zoom) / 2;
                destination.set(x, y, w - x, h - y);
                canvas.drawBitmap(image, null, destination, paint);
            } else {
                paint.setShader(new LinearGradient(0, 0, w, h, ui.dark ? 0xff283851 : 0xff9dbde8,
                        ui.dark ? 0xff514369 : 0xffe1b9ce, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
            }
            canvas.drawColor(ui.dark ? 0x42091223 : 0x20091223);
        }

        private final class SampleIcon extends View {
            private final int index;
            private final RectF iconRect = new RectF();
            private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

            SampleIcon(int index) {
                super(ControlActivity.this);
                this.index = index;
            }

            @Override protected void onDraw(Canvas canvas) {
                int side = Math.min(dp(64), getWidth() * 3 / 4);
                if (side <= 0) return;
                int left = (getWidth() - side) / 2, top = dp(62) - side / 2;
                float x = left + side / 2f;
                Bitmap bmp = renderedBitmaps[index];
                ink.reset();
                ink.setAntiAlias(true);
                ink.setFilterBitmap(true);
                if (bmp != null && !bmp.isRecycled()) {
                    iconRect.set(left, top, left + side, top + side);
                    canvas.drawBitmap(bmp, null, iconRect, ink);
                }
                ink.setTextAlign(Paint.Align.CENTER);
                ink.setColor(Color.WHITE);
                ink.setShadowLayer(dp(3), 0, dp(1), 0x99000000);
                ink.setTextSize(dp(12));
                canvas.drawText(sampleLabels[index], x, dp(116), ink);
            }
        }
    }

    private Bitmap loadPreviewWallpaper() {
        return loadPreviewWallpaper(surfaces != null ? surfaces.background() : SurfaceOptions.LOCK, false);
    }

    private Bitmap loadPreviewWallpaper(int bgMode, boolean presetMode) {
        boolean showPhone = presetMode || ThemePreferences.readPhoneArt(this);
        boolean immersive = !presetMode && appearance != null && appearance.fills(-1);
        String id = bgMode == SurfaceOptions.CUSTOM ? ThemePreferences.readPageCustomWallpaperId(this) : "";
        int preset = -1;
        if (bgMode == SurfaceOptions.PRESET) {
            preset = ThemePreferences.readPagePresetWallpaper(this);
        } else if (bgMode != SurfaceOptions.CUSTOM) {
            preset = currentWallpaperVariant();
            if (preset == 3 && ThemePreferences.readChibiWallpaperFollow(this)) {
                int portrait = currentPortraitVariant();
                if (portrait == 1 || portrait == 2) preset = portrait == 1 ? 4 : 5;
            }
        }
        if (previewWallpaper != null && !previewWallpaper.isRecycled() && previewWallpaperBgMode == bgMode
                && previewWallpaperPreset == preset && previewWallpaperPhoneArt == showPhone
                && previewWallpaperImmersive == immersive
                && id.equals(previewWallpaperCustomId)) {
            return previewWallpaper;
        }
        // Match the host's white-text sampling before fitting the landscape artwork.
        Bitmap portrait = bgMode == SurfaceOptions.CUSTOM
                ? CustomWallpaperStore.decodeBitmap(this, id)
                : CustomWallpaperStore.decodePreset(this, preset, false, showPhone);
        previewWallpaperContrastDim = WallpaperDim.brightnessForWhiteText(portrait);
        previewWallpaper = bgMode == SurfaceOptions.CUSTOM || immersive ? portrait
                : CustomWallpaperStore.decodePreset(this, preset, true, showPhone);
        if (previewWallpaper == null) previewWallpaper = portrait;
        if (portrait != null && portrait != previewWallpaper) portrait.recycle();
        previewWallpaperImmersive = immersive;
        previewWallpaperBgMode = bgMode;
        previewWallpaperPreset = preset;
        previewWallpaperPhoneArt = showPhone;
        previewWallpaperCustomId = id;
        return previewWallpaper;
    }

    private void requestSurfaces(SurfaceOptions options) {
        sendControl(controlIntent().putExtra(SURFACE_OPTIONS, options.encode()), "正在保存页面外观…");
    }

    static int lockChargingChoiceIndex(boolean themeCharging, boolean chibiCharge, int follow) {
        if (!themeCharging) {
            return 1;
        }
        if (chibiCharge) {
            return 3;
        }
        return (follow & ThemePreferences.FOLLOW_CHARGING) != 0 ? 2 : 0;
    }

    static int fingerprintStyleChoiceIndex(boolean themeStyle, boolean accentFollow) {
        if (!themeStyle) {
            return 1;
        }
        return accentFollow ? 2 : 0;
    }

    static int chibiWallpaperChoiceIndex(boolean enabled, boolean follow) {
        if (!enabled) {
            return 1;
        }
        return follow ? 2 : 0;
    }

    static int wallpaperEffectChoiceIndex(boolean enabled, int effect) {
        if (!enabled) {
            return 1;
        }
        if (effect <= 0) {
            return 0;
        }
        return Math.min(effect + 1, WALLPAPER_EFFECT_CHOICES.length - 1);
    }

    private int readLockChargingChoice(int follow) {
        return lockChargingChoiceIndex(
                ThemePreferences.readLockThemeCharging(this),
                ThemePreferences.readChibiCharge(this),
                follow);
    }

    private int readFingerprintStyleChoice() {
        return fingerprintStyleChoiceIndex(
                ThemePreferences.readFingerprintThemeStyle(this),
                ThemePreferences.readFingerprintAccentFollow(this));
    }

    private int readChibiWallpaperChoice() {
        return chibiWallpaperChoiceIndex(
                ThemePreferences.readChibiWallpaperEnabled(this),
                ThemePreferences.readChibiWallpaperFollow(this));
    }

    private int readWallpaperEffectChoice() {
        return wallpaperEffectChoiceIndex(
                ThemePreferences.readWallpaperEffectEnabled(this),
                ThemePreferences.readWallpaperEffect(this));
    }

    private void updateAppearance() {
        boolean wasSyncing = syncing;
        syncing = true;
        int follow = ThemePreferences.readLockFollow(this);
        modificationScopes = ThemePreferences.readScopes(this);
        scopeCustomization.setChecked(appearance.perScope());
        immersive.setChecked(appearance.immersive());
        phoneArt.setChecked(ThemePreferences.readPhoneArt(this));
        chibiWallpaperSelector.value.setText(CHIBI_WALLPAPER_CHOICES[readChibiWallpaperChoice()]);
        wallpaperEffectSelector.value.setText(WALLPAPER_EFFECT_CHOICES[readWallpaperEffectChoice()]);
        globalAdaptation.setChecked(ThemePreferences.readGlobalAdaptation(this));
        disableFlagSecure.setChecked(ThemePreferences.readDisableFlagSecure(this));
        disableScreenRecordProtect.setChecked(ThemePreferences.readDisableScreenRecordProtect(this));
        otaCard.setChecked(ThemePreferences.readOtaCard(this));
        browserHideSearchCard.setChecked(ThemePreferences.readBrowserHideSearchCard(this));
        cardClockThemeGradient.setChecked(ThemePreferences.readCardClockThemeGradient(this));
        iconPreview.update(null);
        iconStyleSelector.value.setText(ICON_STYLE_CHOICES[ThemePreferences.readIconStyle(this)]);
        loadIconSliders();
        if (customIconMasterSwitch != null) {
            customIconMasterSwitch.setChecked(ThemePreferences.readThirdPartyIconRemoveBg(this));
            updateCustomIconListCardState();
        }
        updateCustomIconStyleSelectorUi();
        bannerSync.setChecked(ThemePreferences.readBannerSync(this));
        volumeStyleSelector.value.setText(VOLUME_STYLE_CHOICES[
                choiceIndex(VOLUME_STYLE_VALUES, ThemePreferences.readVolumeStyle(this))]);
        powerSliderSelector.value.setText(POWER_SLIDER_CHOICES[
                choiceIndex(POWER_SLIDER_VALUES, ThemePreferences.readPowerSliderStyle(this))]);
        qsCornerSelector.value.setText(qsCornerLabel(ThemePreferences.readQsCornerRadius(this)));
        characterArt.setChecked(ThemePreferences.readCharacterArt(this));
        autoBrightnessDim.setChecked(ThemePreferences.readAutoBrightnessDim(this));
        muteVolumeDim.setChecked(ThemePreferences.readMuteVolumeDim(this));
        largeTileGlow.setChecked(ThemePreferences.readLargeTileGlow(this));
        tileLiquidGlass.setChecked(ThemePreferences.readTileLiquidGlass(this));
        sliderLiquidEffect.setChecked(ThemePreferences.readSliderLiquidEffect(this));
        tileBlurStyle.setChecked(ThemePreferences.readTileBlurStyle(this));
        applyUiBackground();
        fluidCloudStyleSelector.value.setText(FLUID_CLOUD_STYLE_CHOICES[
                choiceIndex(FLUID_CLOUD_STYLE_VALUES, ThemePreferences.readFluidCloudStyle(this))]);
        lockIslandStyleSelector.value.setText(FLUID_CLOUD_STYLE_CHOICES[
                choiceIndex(FLUID_CLOUD_STYLE_VALUES, ThemePreferences.readLockIslandStyle(this))]);
        lockShortcuts.setChecked(ThemePreferences.readLockShortcuts(this));
        lockSignature.setChecked((LockArtworkProvider.flags(LockArtworkProvider.preferences(this))
                & LockArtworkProvider.SIGNATURE) != 0);
        lockChargingSelector.value.setText(LOCK_CHARGING_CHOICES[readLockChargingChoice(follow)]);
        fingerprintStyleSelector.value.setText(FINGERPRINT_STYLE_CHOICES[readFingerprintStyleChoice()]);
        boolean bgSyncOn = ThemePreferences.readLockPageBgSync(this);
        lockPageBgSync.setChecked(bgSyncOn);
        lockCardShift.setChecked(ThemePreferences.readLockCardShift(this));
        lockHighRefreshRate.setChecked(ThemePreferences.readLockHighRefreshRate(this));
        lockEntryAnimation.setChecked(ThemePreferences.readLockEntryAnimation(this));
        lockWidgetStyleFollow.setChecked(ThemePreferences.readLockWidgetStyleFollow(this));
        boolean cyclicOn = ThemePreferences.readLockCyclicSwipe(this);
        boolean customOn = ThemePreferences.readLockCustomPage(this);
        lockCyclicSwipe.setChecked(cyclicOn);
        lockCustomPage.setChecked(customOn);
        lockPanoramicAod.setChecked(ThemePreferences.readLockPanoramicAod(this));
        String lockOrderRaw = ThemePreferences.readLockPageOrder(this);
        lockBlankTapSelector.value.setText(formatLockBlankTapPages(
                ThemePreferences.readLockBlankTapPages(this), bgSyncOn, customOn, lockOrderRaw));
        themeLocked = ThemePreferences.readLockSystemApplyGuard(this);
        updateThemeLockUi(false);
        lockPageManagerNote.setText("当前顺序：" + formatLockPageOrder(lockOrderRaw, customOn));

        shortcutsSelector.value.setText("左：" + LockScreenShortcuts.label(startShortcut)
                + "\n右：" + LockScreenShortcuts.label(endShortcut));

        int palette = appearance.effectiveMode(-1, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        colorModeSelector.value.setText(PALETTE_CHOICES[palette] + (palette == RenderOptions.CUSTOM
                ? " " + ThemeColorPicker.label(appearance.color()) : ""));
        cardModeSelector.value.setText(CARD_CHOICES[choiceIndex(CARD_VALUES, surfaces.cards())]);
        int bgIdx = Math.max(0, Math.min(BACKGROUND_CHOICES.length - 1, surfaces.background()));
        backgroundModeSelector.value.setText(BACKGROUND_CHOICES[bgIdx]);
        int pagePreset = ThemePreferences.readPagePresetWallpaper(this);
        pagePresetSelector.value.setText(CustomWallpaperStore.PRESET_TITLES[pagePreset]);
        pageCustomWallpaperSelector.value.setText(
                CustomWallpaperStore.themeLabel(ThemePreferences.readPageCustomWallpaperId(this)));
        int desktopMode = ThemePreferences.readDesktopBgMode(this);
        desktopBgModeSelector.value.setText(BACKGROUND_CHOICES[desktopMode]);
        int desktopPreset = ThemePreferences.readDesktopBgPreset(this);
        desktopBgPresetSelector.value.setText(CustomWallpaperStore.PRESET_TITLES[desktopPreset]);
        desktopBgCustomSelector.value.setText(
                CustomWallpaperStore.themeLabel(ThemePreferences.readDesktopBgCustomId(this)));

        boolean perScope = effectivePerScope();
        scopeCardsSelector.value.setText(scopeSummary(CARD_SCOPES,
                i -> surfaces.scopes().get(i).cards() != SurfaceOptions.INHERIT));
        scopeBackgroundsSelector.value.setText(scopeSummary(PAGE_SCOPES,
                i -> surfaces.scopes().get(i).background() != SurfaceOptions.INHERIT));
        scopeColorsSelector.value.setText(scopeSummary(PAGE_SCOPES,
                i -> appearance.overrides().get(i).colorMode() != RenderOptions.INHERIT));
        scopeLandscapeSelector.value.setText(scopeSummary(PAGE_SCOPES,
                i -> appearance.overrides().get(i).landscape() != RenderOptions.INHERIT));

        scopeModDrawer.wrapper.setVisibility(perScope ? View.VISIBLE : View.GONE);
        if (!perScope && scopeModDrawer.open) {
            scopeModDrawer.collapse();
        }
        scopeModDrawer.setCollapsedValue(switch (modificationScopes) {
            case 0 -> "全部停用";
            case ThemePreferences.ALL_MODIFICATION_SCOPES -> "全选（" + ThemePreferences.SCOPE_COUNT + " 项）";
            default -> "已启用 " + Integer.bitCount(modificationScopes) + " / " + ThemePreferences.SCOPE_COUNT + " 项";
        });

        applyThemeColors();
        updateBackgroundPreviews();
        invalidateMaterialPreviews();
        if (themePresetPreview != null) {
            themePresetPreview.invalidate();
        }
        updateScopeHealthUi(false);
        updateControlAvailability();
        syncing = wasSyncing;
    }

    private void updateModule(ThemePreferences.ModuleOptions options) {
        boolean previous = syncing;
        syncing = true;
        moduleEnabled.setChecked(options.enabled());
        selectedStyle = options.style();
        styleSelector.value.setText(selectedStyle.label);
        updateQsThemeVisibility(selectedStyle);
        updateControlAvailability();
        syncing = previous;
    }

    private boolean isSystemUiAvailable() {
        return !effectivePerScope()
                || (modificationScopes & (1 << ThemePreferences.modificationScopeIndex(SYSTEM_UI))) != 0;
    }

    private boolean isScopeEnabled(int scopeIndex) {
        if (scopeIndex < 0) {
            return false;
        }
        return !effectivePerScope()
                || (modificationScopes & (1 << scopeIndex)) != 0;
    }

    private int effectivePageBg(int scopeIndex) {
        if (surfaces == null) {
            return SurfaceOptions.DEFAULT;
        }
        if (effectivePerScope()
                && scopeIndex >= 0 && scopeIndex < surfaces.scopes().size()) {
            int override = surfaces.scopes().get(scopeIndex).background();
            if (override != SurfaceOptions.INHERIT) {
                return override;
            }
        }
        return surfaces.background();
    }

    private boolean hasEffectivePageBgMode(int targetMode) {
        if (surfaces == null) {
            return false;
        }
        boolean perScope = effectivePerScope();
        if (!perScope) {
            return surfaces.background() == targetMode;
        }
        int mask = PAGE_SCOPES & modificationScopes;
        for (int i = 0; i < surfaces.scopes().size(); i++) {
            if ((mask & (1 << i)) != 0 && effectivePageBg(i) == targetMode) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyEffectivePageBg(int... targetModes) {
        for (int mode : targetModes) {
            if (hasEffectivePageBgMode(mode)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyEffectiveCardMode(int targetMode) {
        if (surfaces == null) {
            return false;
        }
        boolean perScope = effectivePerScope();
        if (!perScope) {
            return surfaces.cards() == targetMode;
        }
        int mask = CARD_SCOPES & modificationScopes;
        for (int i = 0; i < surfaces.scopes().size(); i++) {
            if ((mask & (1 << i)) == 0) {
                continue;
            }
            int override = surfaces.scopes().get(i).cards();
            int effective = override == SurfaceOptions.INHERIT ? surfaces.cards() : override;
            if (effective == targetMode) {
                return true;
            }
        }
        return false;
    }

    private static void setVisible(View view, boolean visible) {
        if (view != null) {
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void updateDependentSliderStates() {
        if (backdropBlurSlider != null && transparencySlider != null) {
            boolean active = transparencySlider.getProgress() > 0;
            backdropBlurSlider.setEnabled(active && !waiting);
            if (backdropBlurSlider.getParent() instanceof View col) {
                col.setAlpha(active ? 1f : 0.45f);
                if (active) {
                    col.setOnClickListener(null);
                    col.setClickable(false);
                } else {
                    col.setClickable(true);
                    col.setOnClickListener(v -> Toast.makeText(this,
                            "请先调高「透明度」，再调节背景模糊", Toast.LENGTH_SHORT).show());
                }
            }
            setVisible(bgBackdropBlurHint, !active);
        }
        if (glassDispersionSlider != null && glassRefractionSlider != null) {
            boolean active = sliderValue(glassRefractionSlider, 100) > 0;
            glassDispersionSlider.setEnabled(active && !waiting);
            if (glassDispersionSlider.getParent() instanceof View col) {
                col.setAlpha(active ? 1f : 0.45f);
            }
        }
        if (glassGyroSensitivitySlider != null && glassGyroSwitch != null) {
            boolean active = glassGyroSwitch.isChecked();
            glassGyroSensitivitySlider.setEnabled(active && !waiting);
            if (glassGyroSensitivitySlider.getParent() instanceof View col) {
                col.setAlpha(active ? 1f : 0.45f);
            }
        }
    }

    private boolean isViewEffectivelyVisible(View view) {
        if (view == null) {
            return false;
        }
        View cur = view;
        while (cur != null) {
            if (cur != view && (cur instanceof ScrollView || screens.contains(cur))) {
                return true;
            }
            if (cur.getVisibility() != View.VISIBLE) {
                return false;
            }
            cur = cur.getParent() instanceof View parent ? parent : null;
        }
        return true;
    }

    private void updateQsThemeVisibility(Style style) {
        boolean x = isSystemUiAvailable() && customThemeActive && moduleEnabled.isChecked();
        boolean isOff = style == Style.OFF;
        boolean isColor = style == Style.COLOR;
        boolean qsOptionsVisible = x && (isOff || qsTheme.isChecked());
        styleSpecificOptionsCard.setVisibility(x && isColor ? View.VISIBLE : View.GONE);
        ongoingGradientRow.setVisibility(x && isColor ? View.VISIBLE : View.GONE);
        notificationDarkSolidRow.setVisibility(x && isColor ? View.VISIBLE : View.GONE);
        notificationDarkSolidDivider.setVisibility(x && isColor ? View.VISIBLE : View.GONE);
        qsThemeRow.setVisibility(x && !isOff ? View.VISIBLE : View.GONE);
        tileBlurStyleRow.setVisibility(x && !isOff && !qsTheme.isChecked() ? View.VISIBLE : View.GONE);
        qsCornerSelector.wrapper.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        qsCornerDivider.setVisibility(!isOff && qsOptionsVisible ? View.VISIBLE : View.GONE);
        characterArtRow.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        autoBrightnessDimRow.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        muteVolumeDimRow.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        largeTileGlowRow.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        tileLiquidGlassRow.setVisibility(qsOptionsVisible ? View.VISIBLE : View.GONE);
        sliderLiquidEffectRow.setVisibility((qsOptionsVisible && tileLiquidGlass.isChecked()) ? View.VISIBLE : View.GONE);
        setVisible(wrapperOf(bannerSync), x && !isOff);
        syncCardGroupDividers(styleSpecificOptionsCard);
        syncCardGroupDividers(controlCenterOptionsCard);
        syncCardGroupDividers(notificationOptionsCard);
    }

    private void updateControlAvailability() {
        for (View view : controls) {
            setRowEnabled(view, !waiting);
        }
        boolean moduleSwitchAvailable = ThemePreferences.isModuleSwitchAvailable(
                waiting, moduleProbeActive, customThemeActive);
        setRowEnabled(moduleEnabled, moduleSwitchAvailable);
        if (moduleEnabledRow != null) {
            moduleEnabledRow.setEnabled(!waiting);
            moduleEnabledRow.setAlpha(moduleSwitchAvailable ? 1f : 0.55f);
        }
        if (themeLockButton != null) {
            themeLockButton.setAlpha(!waiting && moduleProbeActive ? 1f : 0.45f);
        }
        boolean presetAvailable = moduleSwitchAvailable && moduleEnabled.isChecked();
        if (themePresetPill != null) {
            themePresetPill.setEnabled(presetAvailable);
        }
        if (themePresetCustomSwitch != null) {
            themePresetCustomSwitch.setEnabled(!waiting);
            themePresetCustomSwitch.setAlpha(1f);
        }
        if (themePresetCustomRow != null) {
            setRowEnabled(themePresetCustomRow, !waiting);
        }
        updateModuleEnabledNote();
        updateCurrentThemeNote();
        updateUnactivatedGuideUi();
        if (appearance == null || surfaces == null) {
            return;
        }

        boolean m = moduleProbeActive && customThemeActive && moduleEnabled.isChecked();
        boolean systemUiAvailable = isSystemUiAvailable();
        boolean x = systemUiAvailable && m;
        for (View view : systemUiControls) {
            setVisible(wrapperOf(view), x);
        }
        updateQsThemeVisibility(selectedStyle);
        setVisible(notificationsEmptyCard, !x);

        // Lockscreen page linkages
        int[] activeLockPages = ThemePreferences.parseLockPageOrder(
                ThemePreferences.readLockPageOrder(this), lockCustomPage.isChecked());
        boolean hasCardPage = containsLockPage(activeLockPages, ThemePreferences.LOCK_PAGE_CARD);
        boolean hasSystemLockPage = containsLockPage(activeLockPages, ThemePreferences.LOCK_PAGE_SYSTEM);
        setVisible(lockPanoramicAodRow, x && ThemePreferences.isSystemAodEnabled(this));
        setVisible(systemLockStylesRow, x && lockCustomPage.isChecked() && hasSystemLockPage);
        setVisible(shortcutsSelector.wrapper, x && lockShortcuts.isChecked());
        setVisible(wrapperOf(lockWidgetStyleFollow),
                x && ThemePreferences.readIconStyle(this) != ThemePreferences.ICON_STYLE_DEFAULT);
        setVisible(wrapperOf(lockPageBgSync), x && activeLockPages.length > 1);
        setVisible(wrapperOf(lockCyclicSwipe), x && activeLockPages.length > 1);
        setVisible(lockLogoRow, x && !standaloneArtwork);
        setVisible(lockPhoneRow, x && !standaloneArtwork);
        setVisible(lockArtworkOwnerHint, x && standaloneArtwork);
        setVisible(wrapperOf(lockSignature), x);
        setVisible(lockEmptyCard, !x);

        // Wallpaper page linkages
        boolean testMode = isTestModeActive();
        boolean perScope = effectivePerScope();
        boolean hasPageScopes = !perScope || (modificationScopes & PAGE_SCOPES) != 0;
        boolean hasCardScopes = !perScope || (modificationScopes & CARD_SCOPES) != 0;
        boolean hasColorful = isScopeEnabled(ThemePreferences.modificationScopeIndex(DesktopWallpaperArt.PACKAGE));
        boolean hasLauncher = isScopeEnabled(ThemePreferences.modificationScopeIndex("com.android.launcher"));
        boolean hasSettings = isScopeEnabled(ThemePreferences.modificationScopeIndex("com.android.settings"));
        boolean hasBrowser = isScopeEnabled(ThemePreferences.modificationScopeIndex("com.heytap.browser"));
        boolean hasDesktopScope = !perScope || hasColorful || systemUiAvailable;

        boolean hasAnyPageBgNonDefault = hasPageScopes && hasAnyEffectivePageBg(
                SurfaceOptions.COLOR, SurfaceOptions.LOCK, SurfaceOptions.PRESET, SurfaceOptions.CUSTOM);
        boolean hasLandscapeEligible = m && hasPageScopes && hasAnyEffectivePageBg(
                SurfaceOptions.LOCK, SurfaceOptions.PRESET);
        int desktopMode = ThemePreferences.readDesktopBgMode(this);

        setVisible(wrapperOf(globalAdaptation), testMode && m && hasAnyPageBgNonDefault);
        setVisible(backgroundModeSelector.wrapper, m && hasPageScopes);
        setVisible(pagePresetSelector.wrapper, m && hasPageScopes && hasEffectivePageBgMode(SurfaceOptions.PRESET));
        setVisible(pageCustomWallpaperSelector.wrapper,
                m && hasPageScopes && hasEffectivePageBgMode(SurfaceOptions.CUSTOM));
        setVisible(scopeBackgroundsSelector.wrapper, m && perScope && hasPageScopes);
        setVisible(backgroundParamsRow, m && (hasAnyPageBgNonDefault || readUiBgMode() == SurfaceOptions.LOCK));

        setVisible(desktopBgModeSelector.wrapper, m && hasDesktopScope);
        setVisible(desktopBgPresetSelector.wrapper, m && hasDesktopScope && desktopMode == SurfaceOptions.PRESET);
        setVisible(desktopBgCustomSelector.wrapper, m && hasDesktopScope && desktopMode == SurfaceOptions.CUSTOM);

        setVisible(immersiveRow, hasLandscapeEligible);
        setVisible(scopeLandscapeSelector.wrapper, perScope && hasLandscapeEligible);

        boolean phoneArtRelevant = m && (
                (hasPageScopes && hasAnyEffectivePageBg(SurfaceOptions.LOCK, SurfaceOptions.PRESET))
                || (hasDesktopScope && desktopMode != SurfaceOptions.COLOR && desktopMode != SurfaceOptions.CUSTOM)
                || (x && (hasCardPage || ThemePreferences.readLockThemeCharging(this) || characterArt.isChecked()))
                || (hasSettings && otaCard.isChecked()));
        setVisible(wrapperOf(phoneArt), phoneArtRelevant);

        boolean desktopChibiEligible = hasDesktopScope
                && (desktopMode == SurfaceOptions.DEFAULT || desktopMode == SurfaceOptions.LOCK);
        boolean pageChibiEligible = hasPageScopes && hasEffectivePageBgMode(SurfaceOptions.LOCK);
        boolean chibiRelevant = m && hasCardPage && (desktopChibiEligible || pageChibiEligible);
        setVisible(chibiWallpaperSelector.wrapper, chibiRelevant);
        if (chibiWallpaperSelector.note != null) {
            chibiWallpaperSelector.note.setText(desktopChibiEligible && pageChibiEligible
                    ? "切到卡片页时，桌面与页面背景切换为 Q 版样式"
                    : desktopChibiEligible
                            ? "切到卡片页时，桌面壁纸与主题色切换为 Q 版"
                            : "切到卡片页时，页面背景与主题色切换为 Q 版");
        }

        boolean effectRelevant = m && (x || hasColorful);
        setVisible(wallpaperEffectSelector.wrapper, effectRelevant);
        setVisible(wallpaperEmptyCard, !m || (!hasPageScopes && !hasDesktopScope && !x));

        // Theme page linkages
        setVisible(cardModeSelector.wrapper, m && hasCardScopes);
        setVisible(scopeCardsSelector.wrapper, m && perScope && hasCardScopes);
        boolean showIcons = m && (hasLauncher || x);
        setVisible(iconPreview, showIcons);
        setVisible(iconGroup, showIcons);
        setVisible(iconEmptyCard, !showIcons);
        setVisible(iconStyleSelector.wrapper, showIcons);
        IconPackPolicy.Profile pack = GlobalIconStyle.currentIconPackProfile(this);
        boolean packSupported = pack.supportsZipStyle();
        if (iconStyleSelector != null) {
            if (!packSupported) {
                iconStyleSelector.wrapper.setClickable(false);
                iconStyleSelector.wrapper.setEnabled(false);
                iconStyleSelector.wrapper.setAlpha(0.45f);
                iconStyleSelector.value.setText("已自动避让");
            } else {
                iconStyleSelector.wrapper.setClickable(!waiting);
                iconStyleSelector.wrapper.setEnabled(!waiting);
                iconStyleSelector.wrapper.setAlpha(1f);
                int curIconStyle = ThemePreferences.readIconStyle(this);
                iconStyleSelector.value.setText(ICON_STYLE_CHOICES[Math.max(0,
                        Math.min(ICON_STYLE_CHOICES.length - 1, curIconStyle))]);
            }
        }
        boolean showThirdPartyMask = m && hasLauncher && pack.supportsThirdPartyMatte();
        setVisible(customIconStyleSelector.wrapper, showThirdPartyMask);
        setVisible(iconParamsContainer, showThirdPartyMask);
        if (showThirdPartyMask) updateIconSliderStates();
        updateCustomIconListCardState();
        updateCustomIconStyleSelectorUi();
        setVisible(colorModeSelector.wrapper, m && (hasPageScopes || hasLauncher || hasDesktopScope));
        setVisible(scopeColorsSelector.wrapper, m && perScope && hasPageScopes);
        setVisible(wrapperOf(darkTheme), m);
        setVisible(wrapperOf(otaCard), m && hasSettings);
        setVisible(wrapperOf(browserHideSearchCard), m && hasBrowser);
        setVisible(wrapperOf(cardClockThemeGradient), m && (hasLauncher || hasColorful));
        setVisible(themeEmptyCard, !m);

        // More page test-mode-gated scopes & module-dependent toggles
        setVisible(scopesSectionHeader, testMode);
        setVisible(scopesSectionCard, testMode);
        if (!testMode && scopeModDrawer != null && scopeModDrawer.open) {
            scopeModDrawer.collapse();
        }
        setVisible(disableFlagSecureDivider, testMode && m);
        setVisible(wrapperOf(disableFlagSecure), testMode && m);
        setVisible(disableScreenRecordProtectDivider, testMode && m);
        setVisible(wrapperOf(disableScreenRecordProtect), testMode && m);

        // Background params page linkages
        boolean hasImageBg = (hasPageScopes && hasAnyEffectivePageBg(
                SurfaceOptions.LOCK, SurfaceOptions.PRESET, SurfaceOptions.CUSTOM))
                || readUiBgMode() == SurfaceOptions.LOCK;
        boolean bgGeneralVisible = m && (hasAnyPageBgNonDefault || readUiBgMode() == SurfaceOptions.LOCK);
        boolean bgShadeVisible = x && effectivePageBg(ThemePreferences.modificationScopeIndex(SYSTEM_UI))
                != SurfaceOptions.DEFAULT;
        boolean anyBgDrawer = bgGeneralVisible || bgShadeVisible;
        setVisible(bgGeneralDrawerWrapper, bgGeneralVisible);
        setVisible(bgShadeDrawerWrapper, bgShadeVisible);
        if (bgGeneralDrawerNote != null) {
            bgGeneralDrawerNote.setText(hasImageBg ? "图层模糊、亮度、对比度与饱和度" : "亮度、对比度与饱和度");
        }
        setVisible(bgGeneralPreviewBox, bgGeneralVisible);
        setVisible(bgShadePreviewBox, bgShadeVisible);
        if (bgPreviewNote != null) {
            bgPreviewNote.setText(bgGeneralVisible && bgShadeVisible
                    ? "透明度和背景模糊作用于通知、控制中心、电源与全局音量界面；通用调整作用于全部启用页面。"
                    : bgGeneralVisible ? "通用调整作用于全部启用页面。"
                    : "透明度和背景模糊作用于通知、控制中心、电源与全局音量界面。");
        }
        if (layerBlurSlider != null && layerBlurSlider.getParent() instanceof View col) {
            setVisible(col, hasImageBg);
        }
        setVisible(bgPreviewSectionHeading, anyBgDrawer);
        setVisible(bgPreviewCard, anyBgDrawer);
        setVisible(bgParamsSectionHeading, anyBgDrawer);
        setVisible(bgParamsEmptyCard, !anyBgDrawer);

        // Material params page linkages
        int volumeStyle = ThemePreferences.readVolumeStyle(this);
        int powerStyle = ThemePreferences.readPowerSliderStyle(this);
        int iconStyle = ThemePreferences.readIconStyle(this);
        boolean qsOptionsVisible = x && (selectedStyle == Style.OFF || qsTheme.isChecked());
        boolean hasGlassConsumer = m && (
                (x && (selectedStyle == Style.LIQUID_GLASS || selectedStyle == Style.FLAT_GLASS
                        || ThemePreferences.readFluidCloudStyle(this) >= ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS
                        || ThemePreferences.readLockIslandStyle(this) >= ThemePreferences.FLUID_CLOUD_STYLE_FLAT_GLASS
                        || (qsOptionsVisible && tileLiquidGlass.isChecked())
                        || volumeStyle == ThemePreferences.VOLUME_STYLE_GLASS
                        || volumeStyle == ThemePreferences.VOLUME_STYLE_LIQUID_GLASS
                        || volumeStyle == ThemePreferences.VOLUME_STYLE_FLAT_GLASS
                        || powerStyle == ThemePreferences.POWER_SLIDER_GLASS
                        || powerStyle == ThemePreferences.POWER_SLIDER_FLAT_GLASS
                        || iconStyle == 2))
                || (hasCardScopes && (hasAnyEffectiveCardMode(SurfaceOptions.GLASS)
                        || hasAnyEffectiveCardMode(SurfaceOptions.FLAT_GLASS)))
                || (hasLauncher && iconStyle == 2));
        boolean hasSolidConsumer = m && (
                (x && (selectedStyle == Style.COLOR || volumeStyle == 2 || powerStyle == 1))
                || (hasCardScopes && hasAnyEffectiveCardMode(SurfaceOptions.COLOR)));
        boolean showMatParams = m;
        setVisible(matGlassDrawerWrapper, showMatParams);
        setVisible(matSolidDrawerWrapper, showMatParams);
        setVisible(matGradientDrawerWrapper, showMatParams);
        setVisible(matPreviewCard, showMatParams);
        setVisible(matParamsEmptyCard, !showMatParams);

        updateDependentSliderStates();
        syncAllCardDividers();
        if (featuresSearchInput != null && !featuresSearchInput.getText().toString().trim().isEmpty()) {
            filterFeaturesSearch(featuresSearchInput.getText().toString());
        }
    }

    private void syncAllCardDividers() {
        syncCardGroupDividers(styleCardGroup);
        syncCardGroupDividers(styleSpecificOptionsCard);
        syncCardGroupDividers(controlCenterOptionsCard);
        syncCardGroupDividers(notificationOptionsCard);
        for (LinearLayout group : cardGroups) {
            syncCardGroupDividers(group);
        }
    }

    private View wrapperOf(View view) {
        if (view == null) {
            return null;
        }
        if (view instanceof Switch toggle) {
            return toggle.getTag() instanceof View wrapper ? wrapper : null;
        }
        if (view == systemLockStylesRow) {
            return view;
        }
        return view.getParent() instanceof View parent ? parent : null;
    }

    private static void syncCardGroupDividers(View cardView) {
        if (!(cardView instanceof ViewGroup card)) {
            return;
        }
        boolean seenVisible = false;
        for (int i = 0; i < card.getChildCount(); i++) {
            View child = card.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (child instanceof ViewGroup wrapper && wrapper.getChildCount() >= 2) {
                View first = wrapper.getChildAt(0);
                if (!(first instanceof ViewGroup) && !(first instanceof TextView)
                        && !(first instanceof ImageView)) {
                    first.setVisibility(seenVisible ? View.VISIBLE : View.GONE);
                }
            }
            seenVisible = true;
        }
        card.setVisibility(seenVisible ? View.VISIBLE : View.GONE);
    }

    private static boolean containsLockPage(int[] pages, int target) {
        for (int page : pages) {
            if (page == target) {
                return true;
            }
        }
        return false;
    }

    private static TextView noteViewOf(Switch toggle) {
        if (!(toggle.getTag() instanceof ViewGroup wrapper) || wrapper.getChildCount() == 0) {
            return null;
        }
        View last = wrapper.getChildAt(wrapper.getChildCount() - 1);
        if (last instanceof ViewGroup row && row.getChildCount() > 0
                && row.getChildAt(0) instanceof ViewGroup texts && texts.getChildCount() > 1
                && texts.getChildAt(1) instanceof TextView noteView) {
            return noteView;
        }
        return null;
    }

    private void updateModuleEnabledNote() {
        if (moduleEnabledNote == null) {
            return;
        }
        moduleEnabledNote.setText(ThemePreferences.formatModuleEnabledNote(
                scopeProbeReceived, moduleProbeActive, customThemeActive, moduleEnabled.isChecked()));
    }

    private void updateUnactivatedGuideUi() {
        boolean showGuide = ThemePreferences.shouldShowUnactivatedGuide(scopeProbeReceived, moduleProbeActive);
        setVisible(unactivatedGuideDivider, showGuide);
        setVisible(unactivatedGuideBox, showGuide);
        if (unactivatedRestartButton != null) {
            unactivatedRestartButton.setEnabled(!waiting);
            unactivatedRestartButton.setAlpha(waiting ? 0.5f : 1f);
        }
        if (unactivatedReprobeButton != null) {
            unactivatedReprobeButton.setEnabled(!waiting);
            unactivatedReprobeButton.setAlpha(waiting ? 0.5f : 1f);
        }
    }

    private void cancelPendingReprobes() {
        if (pendingReprobeFirst != null) {
            reprobeHandler.removeCallbacks(pendingReprobeFirst);
            pendingReprobeFirst = null;
        }
        if (pendingReprobeRetry != null) {
            reprobeHandler.removeCallbacks(pendingReprobeRetry);
            pendingReprobeRetry = null;
        }
    }

    private void scheduleAutoReprobeAfterSystemUiRestart() {
        cancelPendingReprobes();
        pendingReprobeFirst = () -> {
            pendingReprobeFirst = null;
            if (!isFinishing() && !isDestroyed() && !waiting) {
                sendControl(controlIntent().putExtra(SHORTCUT_QUERY, true), "正在检测模块激活状态…");
                probePhoneInjection();
            }
        };
        pendingReprobeRetry = () -> {
            pendingReprobeRetry = null;
            if (!isFinishing() && !isDestroyed() && !waiting && !moduleProbeActive) {
                sendControl(controlIntent().putExtra(SHORTCUT_QUERY, true), "正在重新检测模块激活状态…");
                probePhoneInjection();
            }
        };
        reprobeHandler.postDelayed(pendingReprobeFirst, 3500L);
        reprobeHandler.postDelayed(pendingReprobeRetry, 7500L);
    }

    private void restartScopesViaRoot(List<String> packages, boolean includePhoneNotice) {
        if (waiting) {
            return;
        }
        cancelPendingReprobes();
        waiting = true;
        controls.forEach(view -> view.setEnabled(false));
        updateUnactivatedGuideUi();
        final List<String> snapshot = new ArrayList<>(packages);
        new Thread(() -> {
            RootScopeRestarter.Result result = RootScopeRestarter.restart(snapshot, includePhoneNotice);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                waiting = false;
                if (result.success() && staleScopeRequired) {
                    staleScopeRequired = false;
                    staleScopeRetriedFallback = false;
                }
                updateControlAvailability();
                Toast.makeText(ControlActivity.this, result.message(), Toast.LENGTH_LONG).show();
                if (result.systemUiRestarted()) {
                    scheduleAutoReprobeAfterSystemUiRestart();
                } else if (staleScopeRequired) {
                    showStaleScopeDialog(result.message());
                }
            });
        }, "NotificationGlassRootRestart").start();
    }

    private static void setRowEnabled(View target, boolean enabled) {
        target.setEnabled(enabled);
        target.setAlpha(enabled ? 1f : 0.45f);
    }

    private static String formatLockPageOrder(String rawOrder, boolean systemAllowed) {
        int[] pages = ThemePreferences.parseLockPageOrder(rawOrder, systemAllowed);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pages.length; i++) {
            if (i > 0) {
                sb.append(" → ");
            }
            sb.append(ThemePreferences.lockPageLabel(pages[i]));
        }
        if (pages.length == 1) {
            sb.append("（单页）");
        }
        return sb.toString();
    }

    private static String formatLockBlankTapPages(int mask, boolean bgSyncOn, boolean customOn, String rawOrder) {
        int[] pages = ThemePreferences.parseLockPageOrder(rawOrder, customOn);
        StringBuilder sb = new StringBuilder();
        for (int pageId : pages) {
            boolean eligible = pageId == ThemePreferences.LOCK_PAGE_PORTRAIT || bgSyncOn;
            if (eligible && (mask & (1 << pageId)) != 0) {
                if (sb.length() > 0) {
                    sb.append("、");
                }
                sb.append(ThemePreferences.lockPageLabel(pageId));
            }
        }
        return sb.length() == 0 ? "已关闭" : sb.toString();
    }

    private void chooseLockBlankTapPages(View anchor) {
        boolean bgSyncOn = ThemePreferences.readLockPageBgSync(this);
        boolean customOn = ThemePreferences.readLockCustomPage(this);
        int savedMask = ThemePreferences.readLockBlankTapPages(this);
        int[] pages = ThemePreferences.parseLockPageOrder(
                ThemePreferences.readLockPageOrder(this), customOn);

        LinearLayout container = ui.column();
        container.setPadding(dp(18), dp(12), dp(18), dp(6));
        TextView hint = ui.text(bgSyncOn
                ? "勾选允许点击空白处切换壁纸的锁屏页面"
                : "未开启锁屏页面背景同步时，使用独立/默认壁纸的页面不可勾选", 12.5f, ui.secondary);
        hint.setPadding(dp(2), 0, dp(2), dp(10));
        container.addView(hint);

        CheckBox[] boxes = new CheckBox[pages.length];
        boolean[] enabledFlags = new boolean[pages.length];
        for (int i = 0; i < pages.length; i++) {
            int pageId = pages[i];
            boolean enabled = pageId == ThemePreferences.LOCK_PAGE_PORTRAIT || bgSyncOn;
            enabledFlags[i] = enabled;

            LinearLayout row = ui.horizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(ui.surface);
            rowBg.setCornerRadius(dp(12));
            rowBg.setStroke(dp(1), ui.divider);
            row.setBackground(rowBg);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(8);

            CheckBox box = new CheckBox(this);
            box.setChecked(enabled && (savedMask & (1 << pageId)) != 0);
            box.setEnabled(enabled);
            boxes[i] = box;
            row.addView(box);

            LinearLayout texts = ui.column();
            texts.addView(ui.text(ThemePreferences.lockPageLabel(pageId), 15, ui.primary));
            if (!enabled) {
                String disabledReason = pageId == ThemePreferences.LOCK_PAGE_SYSTEM
                        ? "使用系统默认壁纸（需先开启背景同步）"
                        : "未同步锁屏主页壁纸（需先开启背景同步）";
                texts.addView(ui.text(disabledReason, 12, ui.secondary));
                row.setAlpha(0.45f);
            } else {
                row.setOnClickListener(v -> box.setChecked(!box.isChecked()));
            }
            LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
            textLp.setMarginStart(dp(6));
            row.addView(texts, textLp);
            container.addView(row, rowLp);
        }

        new AlertDialog.Builder(this)
                .setTitle("点击空白切换壁纸页面")
                .setView(container)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    int nextMask = savedMask;
                    for (int i = 0; i < pages.length; i++) {
                        int bit = 1 << pages[i];
                        if (enabledFlags[i]) {
                            if (boxes[i].isChecked()) {
                                nextMask |= bit;
                            } else {
                                nextMask &= ~bit;
                            }
                        }
                    }
                    sendControl(controlIntent().putExtra(LOCK_BLANK_TAP_PAGES, nextMask),
                            "正在保存点击空白切换壁纸页面…");
                })
                .show();
    }

    private void chooseLockPageOrder(View anchor) {
        boolean systemAllowed = ThemePreferences.readLockCustomPage(this);
        String savedOrder = ThemePreferences.readLockPageOrder(this);
        int[] active = ThemePreferences.parseLockPageOrder(savedOrder, systemAllowed);

        List<Integer> order = new ArrayList<>();
        List<Boolean> checked = new ArrayList<>();
        for (int id : active) {
            order.add(id);
            checked.add(true);
        }
        int[] candidates = systemAllowed
                ? new int[]{ThemePreferences.LOCK_PAGE_CARD, ThemePreferences.LOCK_PAGE_PORTRAIT,
                        ThemePreferences.LOCK_PAGE_SYSTEM}
                : new int[]{ThemePreferences.LOCK_PAGE_CARD, ThemePreferences.LOCK_PAGE_PORTRAIT};
        for (int candidate : candidates) {
            if (!order.contains(candidate)) {
                order.add(candidate);
                checked.add(false);
            }
        }

        LinearLayout container = ui.column();
        container.setPadding(dp(18), dp(12), dp(18), dp(6));
        TextView hint = ui.text("按住右侧 ≡ 上下拖动调整顺序，勾选启用页面（锁屏主页不可删除）", 12.5f, ui.secondary);
        hint.setPadding(dp(2), 0, dp(2), dp(6));
        container.addView(hint);

        TextView preview = ui.text("", 13.5f, ui.accent);
        preview.setPadding(dp(2), 0, dp(2), dp(10));
        container.addView(preview);

        LinearLayout listContainer = ui.column();
        listContainer.setClipChildren(false);
        listContainer.setClipToPadding(false);
        container.setClipChildren(false);
        container.setClipToPadding(false);
        container.addView(listContainer);

        Runnable updatePreview = () -> {
            StringBuilder sb = new StringBuilder("当前顺序：");
            int enabledCount = 0;
            for (int i = 0; i < order.size(); i++) {
                if (checked.get(i)) {
                    if (enabledCount > 0) {
                        sb.append(" → ");
                    }
                    sb.append(ThemePreferences.lockPageLabel(order.get(i)));
                    enabledCount++;
                }
            }
            if (enabledCount == 1) {
                sb.append("（单页）");
            }
            preview.setText(sb.toString());
        };

        for (int i = 0; i < order.size(); i++) {
            int pageId = order.get(i);
            boolean lockedHome = pageId == ThemePreferences.LOCK_PAGE_PORTRAIT;
            LinearLayout row = ui.horizontal();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(6), dp(8));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(ui.surface);
            rowBg.setCornerRadius(dp(12));
            rowBg.setStroke(dp(1), ui.divider);
            row.setBackground(rowBg);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(8);

            CheckBox box = new CheckBox(this);
            box.setChecked(lockedHome || checked.get(i));
            if (lockedHome) {
                checked.set(i, true);
                box.setEnabled(false);
                box.setAlpha(0.45f);
            } else {
                box.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    int currentIdx = listContainer.indexOfChild(row);
                    if (currentIdx < 0 || currentIdx >= checked.size()) {
                        return;
                    }
                    checked.set(currentIdx, isChecked);
                    updatePreview.run();
                });
            }
            row.addView(box);

            String pageTitle = lockedHome
                    ? ThemePreferences.lockPageLabel(pageId) + "（不可删除）"
                    : ThemePreferences.lockPageLabel(pageId);
            TextView label = ui.text(pageTitle, 15, ui.primary);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, -2, 1f);
            labelLp.setMarginStart(dp(4));
            row.addView(label, labelLp);

            TextView dragHandle = ui.text("≡", 20, ui.secondary);
            dragHandle.setGravity(Gravity.CENTER);
            dragHandle.setMinimumWidth(dp(44));
            dragHandle.setMinimumHeight(dp(40));
            final float[] startRawY = new float[1];
            dragHandle.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> {
                        startRawY[0] = event.getRawY();
                        row.setElevation(dp(6));
                        row.setAlpha(0.92f);
                        if (row.getParent() != null) {
                            row.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        int idx = listContainer.indexOfChild(row);
                        if (idx < 0) {
                            return true;
                        }
                        float dy = event.getRawY() - startRawY[0];
                        int step = Math.max(dp(48), row.getHeight() + dp(8));
                        if (dy > step * 0.5f && idx < order.size() - 1) {
                            int movedId = order.remove(idx);
                            boolean movedChecked = checked.remove(idx);
                            order.add(idx + 1, movedId);
                            checked.add(idx + 1, movedChecked);
                            listContainer.removeViewAt(idx);
                            listContainer.addView(row, idx + 1);
                            startRawY[0] += step;
                            dy = event.getRawY() - startRawY[0];
                            updatePreview.run();
                        } else if (dy < -step * 0.5f && idx > 0) {
                            int movedId = order.remove(idx);
                            boolean movedChecked = checked.remove(idx);
                            order.add(idx - 1, movedId);
                            checked.add(idx - 1, movedChecked);
                            listContainer.removeViewAt(idx);
                            listContainer.addView(row, idx - 1);
                            startRawY[0] -= step;
                            dy = event.getRawY() - startRawY[0];
                            updatePreview.run();
                        }
                        row.setTranslationY(dy);
                        return true;
                    }
                    case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        row.animate().translationY(0f).setDuration(120L).start();
                        row.setElevation(0f);
                        row.setAlpha(1f);
                        if (row.getParent() != null) {
                            row.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        updatePreview.run();
                        return true;
                    }
                    default -> {
                        return false;
                    }
                }
            });
            row.addView(dragHandle);
            listContainer.addView(row, rowLp);
        }
        updatePreview.run();

        new AlertDialog.Builder(this)
                .setTitle("锁屏页面管理")
                .setView(container)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (dialog, which) -> {
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < order.size(); i++) {
                        if (checked.get(i)) {
                            if (out.length() > 0) {
                                out.append(',');
                            }
                            out.append(order.get(i));
                        }
                    }
                    if (!systemAllowed && savedOrder.contains(String.valueOf(ThemePreferences.LOCK_PAGE_SYSTEM))) {
                        if (out.length() > 0) {
                            out.append(',');
                        }
                        out.append(ThemePreferences.LOCK_PAGE_SYSTEM);
                    }
                    String normalized = ThemePreferences.normalizeLockPageOrder(out.toString(), true);
                    sendControl(controlIntent().putExtra(LOCK_PAGE_ORDER, normalized),
                            "正在保存锁屏页面顺序…");
                })
                .show();
    }

    private void chooseShortcutSide(View anchor) {
        String[] parentItems = {
                "左侧：" + LockScreenShortcuts.label(startShortcut),
                "右侧：" + LockScreenShortcuts.label(endShortcut)
        };
        ui.showCascadingChoicePopup(anchor, parentItems, null, new SettingsUi.CascadingListener() {
            @Override
            public SettingsUi.ChoiceList subChoices(int parentIndex) {
                String current = parentIndex == 0 ? startShortcut : endShortcut;
                String[] labels = LockScreenShortcuts.ACTION_LABELS;
                boolean[] enabledMask = new boolean[labels.length];
                for (int i = 0; i < labels.length; i++) {
                    enabledMask[i] = pictorialAvailable || !"pictorial".equals(LockScreenShortcuts.ACTIONS.get(i));
                }
                int selected = LockScreenShortcuts.ACTIONS.indexOf(current == null ? "" : current);
                return new SettingsUi.ChoiceList(labels, selected, enabledMask);
            }

            @Override
            public void onSubSelect(int parentIndex, int childIndex) {
                sendControl(controlIntent().putExtra(SHORTCUT_SIDE, parentIndex)
                        .putExtra(SHORTCUT_ACTION, LockScreenShortcuts.ACTIONS.get(childIndex)),
                        "正在保存锁屏快捷入口…");
            }
        });
    }

    private static int countScopes(int applicable, IntPredicate matches) {
        int count = 0;
        for (int scope = 0; scope < ThemePreferences.SCOPE_COUNT; scope++) {
            if ((applicable & (1 << scope)) != 0 && matches.test(scope)) {
                count++;
            }
        }
        return count;
    }

    private static String scopeSummary(int applicable, IntPredicate customized) {
        int count = countScopes(applicable, customized);
        return count == 0 ? "全部跟随全局" : "已自定义 " + count + " 项";
    }

    private void chooseScopeCascading(View anchor, int applicable, SettingsUi.CascadingListener listener) {
        String[] scopeLabels = scopeChoices().labels();
        String[] labels = new String[Integer.bitCount(applicable)];
        boolean[] enabledMask = new boolean[labels.length];
        int[] indices = new int[labels.length];
        int row = 0;
        for (int scope = 0; scope < scopeLabels.length; scope++) {
            int bit = 1 << scope;
            if ((applicable & bit) != 0) {
                labels[row] = scopeLabels[scope];
                enabledMask[row] = (modificationScopes & bit) != 0;
                indices[row++] = scope;
            }
        }
        ui.showCascadingChoicePopup(anchor, labels, enabledMask, new SettingsUi.CascadingListener() {
            @Override
            public SettingsUi.ChoiceList subChoices(int parentIndex) {
                return listener.subChoices(indices[parentIndex]);
            }

            @Override
            public void onSubSelect(int parentIndex, int childIndex) {
                listener.onSubSelect(indices[parentIndex], childIndex);
            }
        });
    }

    private void chooseScopeSurface(View anchor, boolean card, int available) {
        String[] modes = card ? CARD_CHOICES : BACKGROUND_CHOICES;
        String[] items = new String[modes.length + 1];
        items[0] = "跟随全局";
        System.arraycopy(modes, 0, items, 1, modes.length);
        chooseScopeCascading(anchor, available, new SettingsUi.CascadingListener() {
            @Override
            public SettingsUi.ChoiceList subChoices(int scope) {
                SurfaceOptions.Choice saved = surfaces.scopes().get(scope);
                int current = card
                        ? (saved.cards() == SurfaceOptions.INHERIT ? 0 : choiceIndex(CARD_VALUES, saved.cards()) + 1)
                        : saved.background() + 1;
                return new SettingsUi.ChoiceList(items, current, null);
            }

            @Override
            public void onSubSelect(int scope, int position) {
                int mode = position == 0 ? SurfaceOptions.INHERIT
                        : (card ? CARD_VALUES[position - 1] : position - 1);
                requestSurfaces(surfaces.withMode(card, scope, mode));
            }
        });
    }

    private void chooseScopeColor(View anchor, int available) {
        String[] choices = {"跟随全局", "保持原样", "锁屏主页取色", "自定义颜色"};
        chooseScopeCascading(anchor, available, new SettingsUi.CascadingListener() {
            @Override
            public SettingsUi.ChoiceList subChoices(int scope) {
                RenderOptions.Override value = appearance.overrides().get(scope);
                return new SettingsUi.ChoiceList(choices, value.colorMode() + 1, null);
            }

            @Override
            public void onSubSelect(int scope, int which) {
                int selected = which - 1;
                int color = appearance.overrides().get(scope).color();
                if (selected == RenderOptions.CUSTOM) {
                    ThemeColorPicker.show(ControlActivity.this, color,
                            picked -> saveColor(scope, selected, picked));
                } else {
                    saveColor(scope, selected, color);
                }
            }
        });
    }

    private void chooseColor(View anchor, int scope) {
        boolean isGlobal = scope < 0;
        RenderOptions.Override value = isGlobal ? null : appearance.overrides().get(scope);
        String[] choices = isGlobal ? PALETTE_CHOICES
                : new String[]{"跟随全局", "保持原样", "锁屏主页取色", "自定义颜色"};
        int current = isGlobal ? appearance.effectiveMode(-1,
                (ThemePreferences.readLockFollow(this) & ThemePreferences.FOLLOW_COLOR) != 0)
                : value.colorMode() + 1;
        ui.showChoicePopup(anchor, choices, current, null, which -> {
            int selected = isGlobal ? which : which - 1;
            int color = isGlobal ? appearance.color() : value.color();
            if (selected == RenderOptions.CUSTOM) {
                ThemeColorPicker.show(this, color, picked -> saveColor(scope, selected, picked));
            } else {
                saveColor(scope, selected, color);
            }
        });
    }

    private void saveColor(int scope, int mode, int color) {
        int follow = ThemePreferences.readLockFollow(this);
        int global = scope < 0 ? mode : appearance.effectiveMode(-1, (follow & ThemePreferences.FOLLOW_COLOR) != 0);
        RenderOptions updated = new RenderOptions(appearance.perScope(), true, global,
                scope < 0 ? color : appearance.color(), appearance.immersive(), appearance.overrides());
        if (scope >= 0) {
            updated = updated.withOverride(scope, new RenderOptions.Override(mode, color,
                    appearance.overrides().get(scope).landscape()));
        }
        sendControl(controlIntent().putExtra(RENDER_OPTIONS, updated.encode())
                        .putExtra(LOCK_FOLLOW, follow & ~ThemePreferences.FOLLOW_COLOR),
                "正在保存主题色来源…");
    }

    private void chooseScopeLandscape(View anchor, int available) {
        int eligibleMask = 0;
        for (int i = 0; i < surfaces.scopes().size(); i++) {
            int bit = 1 << i;
            if ((available & bit) != 0) {
                int bg = effectivePageBg(i);
                if (bg == SurfaceOptions.LOCK || bg == SurfaceOptions.PRESET) {
                    eligibleMask |= bit;
                }
            }
        }
        if (eligibleMask == 0) {
            return;
        }
        String[] choices = {"跟随全局", "显示完整壁纸", "启用横屏壁纸放大"};
        chooseScopeCascading(anchor, eligibleMask, new SettingsUi.CascadingListener() {
            @Override
            public SettingsUi.ChoiceList subChoices(int scope) {
                RenderOptions.Override value = appearance.overrides().get(scope);
                return new SettingsUi.ChoiceList(choices, value.landscape() + 1, null);
            }

            @Override
            public void onSubSelect(int scope, int which) {
                RenderOptions.Override value = appearance.overrides().get(scope);
                requestAppearance(appearance.withOverride(scope, new RenderOptions.Override(
                        value.colorMode(), value.color(), which - 1)));
            }
        });
    }

    private void requestAppearance(RenderOptions options) {
        sendControl(controlIntent().putExtra(RENDER_OPTIONS, options.encode()), "正在保存外观选项…");
    }

    private Intent controlIntent() {
        return new Intent(CONTROL).setPackage(SYSTEM_UI);
    }

    private void requestStyle(Style style) {
        Intent request = controlIntent().putExtra(QS_THEME, qsTheme.isChecked())
                .putExtra(ONGOING_SNOWFLAKES, ongoingGradient.isChecked())
                .putExtra(NOTIFICATION_DARK_SOLID, notificationDarkSolid.isChecked())
                .putExtra(DARK_THEME, darkTheme.isChecked());
        if (style != null) {
            request.putExtra(STYLE, style.name());
        }
        sendControl(request, "正在应用选项…");
    }

    private void toggleScopeModifications() {
        String[] labels = restartScopeChoices().labels();
        boolean[] selected = new boolean[labels.length];
        for (int i = 0; i < labels.length; i++) {
            selected[i] = (modificationScopes & (1 << i)) != 0;
        }
        scopeModDrawer.toggle(labels, selected, null, "保存", true, nextChecked -> {
            int next = mask(nextChecked) & ThemePreferences.ALL_MODIFICATION_SCOPES;
            sendControl(controlIntent().putExtra(MODULE_SCOPES, next), "正在保存作用域设置…");
            return true;
        });
    }

    private static int mask(boolean[] selected) {
        int result = 0;
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) {
                result |= 1 << i;
            }
        }
        return result;
    }

    private record ScopeChoices(List<String> packages, String[] labels) {}

    private ScopeChoices scopeChoices() {
        String[] rawPackages = getResources().getStringArray(R.array.xposed_scope);
        String[] baseLabels = getResources().getStringArray(R.array.restart_scope_labels);
        List<String> packages = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (String pkg : rawPackages) {
            if (ThemePreferences.modificationScopeIndex(pkg) < 0) {
                continue;
            }
            int i = packages.size();
            packages.add(pkg);
            labels.add(i < baseLabels.length ? baseLabels[i] : switch (pkg) {
                case "com.oplus.wallpapers" -> "动态壁纸";
                case "com.android.phone" -> "电话服务（通话与移动网络）";
                case "com.android.launcher" -> "桌面";
                case "com.heytap.themestore" -> "壁纸与个性化";
                default -> SubSettingsBackgrounds.labelFor(pkg);
            });
        }
        return new ScopeChoices(packages, labels.toArray(new String[0]));
    }

    private ScopeChoices restartScopeChoices() {
        ScopeChoices base = scopeChoices();
        List<String> packages = new ArrayList<>(base.packages());
        List<String> labels = new ArrayList<>(Arrays.asList(base.labels()));
        if (!packages.contains(UxDesignApplyGuard.PACKAGE)) {
            packages.add(UxDesignApplyGuard.PACKAGE);
            labels.add("壁纸与个性化（主题锁）");
        }
        if (!packages.contains(ThemeStoreApplyGuard.PACKAGE)) {
            packages.add(ThemeStoreApplyGuard.PACKAGE);
            labels.add("主题商店（主题锁）");
        }
        return new ScopeChoices(packages, labels.toArray(new String[0]));
    }

    private void toggleRestartScopes() {
        ScopeChoices choices = restartScopeChoices();
        boolean[] selected = new boolean[choices.labels().length];
        Arrays.fill(selected, true);
        restartDrawer.toggle(choices.labels(), selected, null, "重启", true, nextChecked -> {
            boolean anySelected = false;
            for (boolean checked : nextChecked) {
                if (checked) {
                    anySelected = true;
                    break;
                }
            }
            if (!anySelected) {
                Toast.makeText(this, "请至少勾选一个作用域。", Toast.LENGTH_SHORT).show();
                return false;
            }
            restartScopes(choices.packages(), nextChecked);
            return true;
        });
    }

    private void restartScopes(List<String> packages, boolean[] checked) {
        List<String> requested = new ArrayList<>();
        for (int i = 0; i < packages.size() && i < checked.length; i++) {
            if (checked[i]) {
                requested.add(packages.get(i));
            }
        }
        if (requested.isEmpty()) {
            return;
        }
        boolean restartPhone = requested.remove(PhoneSettingsBackgrounds.PACKAGE);
        if (!moduleProbeActive) {
            restartScopesViaRoot(requested, restartPhone);
            return;
        }
        if (restartPhone && requested.isEmpty()) {
            if (waiting) {
                return;
            }
            waiting = true;
            controls.forEach(view -> view.setEnabled(false));
            Intent phoneIntent = new Intent(RESTART_PHONE).setPackage(PhoneSettingsBackgrounds.PACKAGE);
            sendOrderedBroadcast(phoneIntent, null, new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent response) {
                    waiting = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    updateControlAvailability();
                    if (getResultCode() == RESULT_OK) {
                        markPhoneInjectionConfirmed();
                        String msg = getResultData() != null ? getResultData() : "电话服务即将重启。";
                        Toast.makeText(ControlActivity.this, msg, Toast.LENGTH_LONG).show();
                    } else if (ThemePreferences.shouldShowPhoneFirstRebootGuide(
                            false, isPhoneInjectionConfirmed())) {
                        showPhoneFirstRebootDialog(false);
                    } else {
                        Toast.makeText(ControlActivity.this,
                                ThemePreferences.phoneRestartFallbackMessage(true),
                                Toast.LENGTH_LONG).show();
                    }
                }
            }, null, RESULT_CANCELED, null, null);
            return;
        }
        if (restartPhone) {
            if (waiting) {
                return;
            }
            waiting = true;
            controls.forEach(view -> view.setEnabled(false));
            Intent phoneIntent = new Intent(RESTART_PHONE).setPackage(PhoneSettingsBackgrounds.PACKAGE);
            sendOrderedBroadcast(phoneIntent, null, new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent response) {
                    waiting = false;
                    if (isFinishing() || isDestroyed()) {
                        pendingPhoneRebootGuide = false;
                        return;
                    }
                    String phoneResult;
                    if (getResultCode() == RESULT_OK) {
                        markPhoneInjectionConfirmed();
                        pendingPhoneRebootGuide = false;
                        phoneResult = getResultData() != null ? getResultData() : "电话服务即将重启。";
                    } else if (ThemePreferences.shouldShowPhoneFirstRebootGuide(
                            false, isPhoneInjectionConfirmed())) {
                        pendingPhoneRebootGuide = true;
                        phoneResult = null;
                    } else {
                        pendingPhoneRebootGuide = false;
                        phoneResult = ThemePreferences.phoneRestartFallbackMessage(true);
                    }
                    Intent request = new Intent(RESTART).setPackage(SYSTEM_UI)
                            .putExtra(RESTART_PACKAGES, requested.toArray(new String[0]));
                    sendControl(request, "正在重启所选作用域…", phoneResult);
                }
            }, null, RESULT_CANCELED, null, null);
            return;
        }
        Intent request = new Intent(RESTART).setPackage(SYSTEM_UI)
                .putExtra(RESTART_PACKAGES, requested.toArray(new String[0]));
        sendControl(request, "正在重启所选作用域…", null);
    }

    private void sendControl(Intent intent, String message) {
        sendControl(intent, message, null);
    }

    private void sendControl(Intent intent, String message, String extraMessage) {
        if (waiting) {
            return;
        }
        if (intent.hasExtra(ICON_STYLE) || intent.hasExtra(THIRD_PARTY_ICON_RADIUS)
                || intent.hasExtra(THIRD_PARTY_ICON_CROP)
                || intent.hasExtra(THIRD_PARTY_ICON_SCALE)
                || intent.hasExtra(THIRD_PARTY_ICON_REMOVE_BG)
                || intent.hasExtra(THIRD_PARTY_ICON_TINT)
                || intent.hasExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH)
                || intent.hasExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH)
                || intent.hasExtra(THIRD_PARTY_ICON_GRADIENT_HUE)
                || intent.hasExtra(ICON_RULES)) {
            iconPreview.update(intent);
        }
        waiting = true;
        controls.forEach(view -> view.setEnabled(false));
        sendOrderedBroadcast(intent, null, new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent response) {
                waiting = false;
                if (isFinishing() || isDestroyed()) {
                    pendingConfigToast = null;
                    pendingConfigData = null;
                    pendingPresetTarget = null;
                    pendingPresetToast = null;
                    pendingResetDefaults = false;
                    pendingPhoneRebootGuide = false;
                    return;
                }
                String text = getResultData();
                if (RESTART.equals(intent.getAction()) && getResultCode() != RESULT_OK && text == null) {
                    String[] pkgs = intent.getStringArrayExtra(RESTART_PACKAGES);
                    boolean phoneNotice = pendingPhoneRebootGuide;
                    pendingPhoneRebootGuide = false;
                    restartScopesViaRoot(pkgs == null ? List.of() : Arrays.asList(pkgs), phoneNotice);
                    return;
                }
                String resultMessage = text == null ? "未收到模块响应，请检查 LSPosed 作用域。" : text;
                String fullMessage = extraMessage != null && !extraMessage.isEmpty()
                        ? extraMessage + "\n" + resultMessage : resultMessage;
                boolean isRestart = RESTART.equals(intent.getAction()) || RESTART_PHONE.equals(intent.getAction());
                boolean volumeSaveFailed = intent.hasExtra(VOLUME_STYLE)
                        && ThemePreferences.readVolumeStyle(ControlActivity.this)
                            != intent.getIntExtra(VOLUME_STYLE, ThemePreferences.VOLUME_STYLE_GRADIENT);
                boolean powerSaveFailed = intent.hasExtra(POWER_SLIDER_STYLE)
                        && ThemePreferences.readPowerSliderStyle(ControlActivity.this)
                            != intent.getIntExtra(POWER_SLIDER_STYLE, ThemePreferences.POWER_SLIDER_GLASS);
                boolean fluidCloudSaveFailed = intent.hasExtra(FLUID_CLOUD_STYLE)
                        && ThemePreferences.readFluidCloudStyle(ControlActivity.this)
                            != intent.getIntExtra(FLUID_CLOUD_STYLE, ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT);
                boolean lockIslandSaveFailed = intent.hasExtra(LOCK_ISLAND_STYLE)
                        && ThemePreferences.readLockIslandStyle(ControlActivity.this)
                            != intent.getIntExtra(LOCK_ISLAND_STYLE, ThemePreferences.FLUID_CLOUD_STYLE_DEFAULT);
                boolean iconStyleSaveFailed = intent.hasExtra(ICON_STYLE)
                        && ThemePreferences.readIconStyle(ControlActivity.this)
                            != intent.getIntExtra(ICON_STYLE, ThemePreferences.ICON_STYLE_DEFAULT);
                boolean thirdPartyRadiusSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_RADIUS)
                        && ThemePreferences.readThirdPartyIconRadius(ControlActivity.this)
                            != intent.getIntExtra(THIRD_PARTY_ICON_RADIUS,
                                    ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT);
                boolean thirdPartyCropSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_CROP)
                        && Math.abs(ThemePreferences.readThirdPartyIconCrop(ControlActivity.this)
                            - intent.getFloatExtra(THIRD_PARTY_ICON_CROP,
                                    ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT)) > 0.015f;
                boolean thirdPartyScaleSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_SCALE)
                        && Math.abs(ThemePreferences.readThirdPartyIconScale(ControlActivity.this)
                            - intent.getFloatExtra(THIRD_PARTY_ICON_SCALE,
                                    ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT)) > 0.015f;
                boolean thirdPartyRemoveBgSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_REMOVE_BG)
                        && ThemePreferences.readThirdPartyIconRemoveBg(ControlActivity.this)
                            != intent.getBooleanExtra(THIRD_PARTY_ICON_REMOVE_BG, false);
                thirdPartyRemoveBgSaveFailed |= intent.hasExtra(ICON_RULES)
                        && !ThemePreferences.iconRules(ControlActivity.this).equals(intent.getStringExtra(ICON_RULES));
                boolean thirdPartyTintSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_TINT)
                        && ThemePreferences.readThirdPartyIconTint(ControlActivity.this)
                            != intent.getIntExtra(THIRD_PARTY_ICON_TINT, ThemePreferences.THIRD_PARTY_ICON_TINT_OFF);
                boolean thirdPartyGlossSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH)
                        && ThemePreferences.readThirdPartyIconGlossStrength(ControlActivity.this)
                            != intent.getIntExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH,
                                    ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT);
                boolean thirdPartyGradientSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH)
                        && ThemePreferences.readThirdPartyIconGradientStrength(ControlActivity.this)
                            != intent.getIntExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH,
                                    ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT);
                boolean thirdPartyHueSaveFailed = intent.hasExtra(THIRD_PARTY_ICON_GRADIENT_HUE)
                        && ThemePreferences.readThirdPartyIconGradientHue(ControlActivity.this)
                            != intent.getIntExtra(THIRD_PARTY_ICON_GRADIENT_HUE,
                                    ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT);
                boolean wallpaperEffectSaveFailed = intent.hasExtra(WALLPAPER_EFFECT)
                        && ThemePreferences.readWallpaperEffect(ControlActivity.this)
                            != intent.getIntExtra(WALLPAPER_EFFECT, ThemePreferences.WALLPAPER_EFFECT_DEFAULT);
                boolean wallpaperEffectEnabledSaveFailed = intent.hasExtra(WALLPAPER_EFFECT_ENABLED)
                        && ThemePreferences.readWallpaperEffectEnabled(ControlActivity.this)
                            != intent.getBooleanExtra(WALLPAPER_EFFECT_ENABLED, true);
                boolean pagePresetSaveFailed = intent.hasExtra(PAGE_PRESET_WALLPAPER)
                        && ThemePreferences.readPagePresetWallpaper(ControlActivity.this)
                            != intent.getIntExtra(PAGE_PRESET_WALLPAPER, 0);
                boolean pageCustomSaveFailed = intent.hasExtra(PAGE_CUSTOM_WALLPAPER_ID)
                        && !ThemePreferences.readPageCustomWallpaperId(ControlActivity.this)
                            .equals(String.valueOf(intent.getStringExtra(PAGE_CUSTOM_WALLPAPER_ID)));
                boolean desktopBgModeSaveFailed = intent.hasExtra(DESKTOP_BG_MODE)
                        && ThemePreferences.readDesktopBgMode(ControlActivity.this)
                            != intent.getIntExtra(DESKTOP_BG_MODE, SurfaceOptions.DEFAULT);
                boolean desktopBgPresetSaveFailed = intent.hasExtra(DESKTOP_BG_PRESET)
                        && ThemePreferences.readDesktopBgPreset(ControlActivity.this)
                            != intent.getIntExtra(DESKTOP_BG_PRESET, 0);
                boolean desktopBgCustomSaveFailed = intent.hasExtra(DESKTOP_BG_CUSTOM_ID)
                        && !ThemePreferences.readDesktopBgCustomId(ControlActivity.this)
                            .equals(String.valueOf(intent.getStringExtra(DESKTOP_BG_CUSTOM_ID)));
                boolean anySaveFailed = volumeSaveFailed || powerSaveFailed
                        || fluidCloudSaveFailed || lockIslandSaveFailed || iconStyleSaveFailed
                        || thirdPartyRadiusSaveFailed || thirdPartyCropSaveFailed || thirdPartyScaleSaveFailed
                        || thirdPartyRemoveBgSaveFailed || thirdPartyTintSaveFailed
                        || thirdPartyGlossSaveFailed || thirdPartyGradientSaveFailed || thirdPartyHueSaveFailed
                        || wallpaperEffectSaveFailed || wallpaperEffectEnabledSaveFailed
                        || pagePresetSaveFailed || pageCustomSaveFailed
                        || desktopBgModeSaveFailed || desktopBgPresetSaveFailed || desktopBgCustomSaveFailed;
                boolean isBatchConfig = pendingConfigToast != null || pendingPresetToast != null;
                boolean qsSwitchFailed = resultMessage.contains(QS_SWITCH_FAILED);
                if (!isBatchConfig && (isRestart || qsSwitchFailed || volumeSaveFailed || powerSaveFailed
                        || fluidCloudSaveFailed || lockIslandSaveFailed || iconStyleSaveFailed
                        || thirdPartyRadiusSaveFailed || thirdPartyCropSaveFailed || thirdPartyScaleSaveFailed
                        || thirdPartyRemoveBgSaveFailed || thirdPartyTintSaveFailed
                        || thirdPartyGlossSaveFailed || thirdPartyGradientSaveFailed || thirdPartyHueSaveFailed
                        || wallpaperEffectSaveFailed || wallpaperEffectEnabledSaveFailed
                        || pagePresetSaveFailed || pageCustomSaveFailed
                        || desktopBgModeSaveFailed || desktopBgPresetSaveFailed || desktopBgCustomSaveFailed
                        || (screen != 0 && getResultCode() != RESULT_OK))) {
                    Toast.makeText(ControlActivity.this, fullMessage,
                            isRestart ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
                } else if (!isBatchConfig && getResultCode() == RESULT_OK
                        && intent.hasExtra(LOCK_SYSTEM_APPLY_GUARD)
                        && intent.getBooleanExtra(LOCK_SYSTEM_APPLY_GUARD, false)
                        && ThemePreferences.readLockSystemApplyGuard(ControlActivity.this)) {
                    Toast.makeText(ControlActivity.this,
                            "主题锁已开启。如仍被重置，请在 LSPosed 勾选「壁纸与个性化」与「主题商店」后重启作用域。",
                            Toast.LENGTH_LONG).show();
                }
                if (isRestart && staleScopeRequired) {
                    if (getResultCode() == RESULT_OK) {
                        staleScopeRequired = false;
                        staleScopeRetriedFallback = false;
                    } else if (!staleScopeRetriedFallback && RESTART.equals(intent.getAction())
                            && resultMessage.contains("无效的作用域")) {
                        staleScopeRetriedFallback = true;
                        Intent fallback = new Intent(RESTART).setPackage(SYSTEM_UI)
                                .putExtra(RESTART_PACKAGES, new String[]{SYSTEM_UI});
                        sendControl(fallback, "旧版系统界面不识别新增作用域，正在兼容重启系统界面…", null);
                        return;
                    } else {
                        showStaleScopeDialog(fullMessage);
                    }
                }
                if (RESTART.equals(intent.getAction()) && pendingPhoneRebootGuide) {
                    pendingPhoneRebootGuide = false;
                    showPhoneFirstRebootDialog(getResultCode() == RESULT_OK);
                }
                syncing = true;
                updateModule(ThemePreferences.readModule(ControlActivity.this));
                updateOption(qsTheme, ThemePreferences.readNotificationOption(ControlActivity.this, QS_THEME));
                updateQsThemeVisibility(selectedStyle);
                updateOption(ongoingGradient, ThemePreferences.readNotificationOption(
                        ControlActivity.this, ONGOING_SNOWFLAKES));
                updateOption(notificationDarkSolid, ThemePreferences.readNotificationOption(
                        ControlActivity.this, NOTIFICATION_DARK_SOLID));
                updateOption(darkTheme, ThemePreferences.read(ControlActivity.this));
                appearance = RenderOptions.read(ControlActivity.this);
                surfaces = SurfaceOptions.read(ControlActivity.this, appearance);
                materialParams = MaterialParams.refresh(ControlActivity.this);
                if (layerBlurSlider != null) {
                    loadBackgroundSliders(surfaces.params());
                }
                if (glassRefractionSlider != null) {
                    loadMaterialSliders(materialParams);
                }
                boolean presetHandledByBatch = false;
                if (intent.hasExtra(SURFACE_OPTIONS)) {
                    boolean saved = surfaces.encode().equals(intent.getStringExtra(SURFACE_OPTIONS));
                    String batchToast = pendingConfigToast;
                    ConfigBackup.ConfigData batchData = pendingConfigData;
                    boolean wasReset = pendingResetDefaults;
                    Integer presetTarget = pendingPresetTarget;
                    int presetRollback = pendingPresetRollback;
                    String presetToast = pendingPresetToast;
                    pendingConfigToast = null;
                    pendingConfigData = null;
                    pendingResetDefaults = false;
                    pendingPresetTarget = null;
                    pendingPresetToast = null;
                    if (batchToast != null) {
                        presetHandledByBatch = true;
                        boolean batchErrorText = text != null
                                && (text.contains("未能保存") || text.contains("无法识别"));
                        boolean batchOk = getResultCode() == RESULT_OK
                                && text != null && !batchErrorText
                                && !anySaveFailed
                                && saved
                                && (!intent.hasExtra(RENDER_OPTIONS)
                                        || appearance.encode().equals(intent.getStringExtra(RENDER_OPTIONS)))
                                && (!intent.hasExtra(MATERIAL_PARAMS)
                                        || materialParams.encode().equals(intent.getStringExtra(MATERIAL_PARAMS)));
                        if (batchOk) {
                            commitLocalConfigPrefs(batchData, wasReset);
                            activeThemePreset = wasReset ? ThemePreset.NONE : detectCurrentThemePreset();
                            baseThemePreset = ThemePreset.isPresetMode(activeThemePreset)
                                    ? activeThemePreset : ThemePreset.NONE;
                            saveThemePresetMode(activeThemePreset);
                            saveThemePresetBase(baseThemePreset);
                            syncThemePresetUi(false);
                        }
                        if (batchOk && wasReset) {
                            boolean needsRestart = text != null && text.contains("重新加载");
                            showResetDefaultsResultDialog(needsRestart);
                        } else {
                            String message = batchOk ? (qsSwitchFailed ? resultMessage : batchToast)
                                    : (batchErrorText ? text : "配置应用失败，请检查模块是否已激活");
                            Toast.makeText(ControlActivity.this, message,
                                    batchOk && !batchToast.contains("自动回退")
                                            ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                        }
                    } else if (presetToast != null && presetTarget != null) {
                        presetHandledByBatch = true;
                        boolean batchErrorText = text != null
                                && (text.contains("未能保存") || text.contains("无法识别"));
                        boolean styleMatches = !intent.hasExtra(STYLE)
                                || ThemePreferences.readModule(ControlActivity.this).style().name()
                                        .equals(intent.getStringExtra(STYLE));
                        boolean presetOk = getResultCode() == RESULT_OK
                                && text != null && !batchErrorText
                                && !anySaveFailed
                                && saved
                                && styleMatches
                                && (!intent.hasExtra(RENDER_OPTIONS)
                                        || appearance.encode().equals(intent.getStringExtra(RENDER_OPTIONS)))
                                && (!intent.hasExtra(MATERIAL_PARAMS)
                                        || materialParams.encode().equals(intent.getStringExtra(MATERIAL_PARAMS)));
                        if (presetOk) {
                            commitLocalPresetDefaults(presetTarget);
                            activeThemePreset = presetTarget;
                            baseThemePreset = presetTarget;
                            saveThemePresetMode(activeThemePreset);
                            saveThemePresetBase(baseThemePreset);
                            syncThemePresetUi(false);
                            Toast.makeText(ControlActivity.this, qsSwitchFailed ? resultMessage : presetToast,
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            activeThemePreset = presetRollback;
                            syncThemePresetUi(true);
                            Toast.makeText(ControlActivity.this,
                                    batchErrorText ? text : "预设切换失败，请检查模块是否已激活",
                                    Toast.LENGTH_LONG).show();
                        }
                    } else {
                        Toast.makeText(ControlActivity.this, saved ? "已保存页面外观" : "页面外观保存失败",
                                Toast.LENGTH_SHORT).show();
                    }
                } else if (intent.hasExtra(MATERIAL_PARAMS)) {
                    boolean saved = materialParams.encode().equals(intent.getStringExtra(MATERIAL_PARAMS));
                    pendingConfigToast = null;
                    pendingConfigData = null;
                    pendingResetDefaults = false;
                    pendingPresetTarget = null;
                    pendingPresetToast = null;
                    Toast.makeText(ControlActivity.this, saved ? "已保存材质参数" : "材质参数保存失败",
                            Toast.LENGTH_SHORT).show();
                } else {
                    pendingConfigToast = null;
                    pendingConfigData = null;
                    pendingResetDefaults = false;
                    pendingPresetTarget = null;
                    pendingPresetToast = null;
                }
                Bundle result = getResultExtras(false);
                if (intent.getBooleanExtra(SHORTCUT_QUERY, false)) {
                    int api = result == null ? 0 : result.getInt(FRAMEWORK_API, 0);
                    boolean active = api > 0 || getResultCode() == RESULT_OK;
                    String currentApk = getApplicationInfo() != null ? getApplicationInfo().sourceDir : null;
                    String loadedApk = result == null ? null : result.getString(MODULE_PATH);
                    boolean staleSystemUi = active && currentApk != null && !currentApk.equals(loadedApk);
                    boolean localCustomTheme = ThemePreferences.isCustomThemeApplied();
                    customThemeActive = staleSystemUi
                            ? localCustomTheme
                            : (result != null && result.containsKey(CUSTOM_THEME_ACTIVE)
                                    ? (result.getBoolean(CUSTOM_THEME_ACTIVE) || localCustomTheme)
                                    : localCustomTheme);
                    activation.setText(active ? "模块已激活" : "未确认模块激活");
                    framework.setText(api > 0 ? "Xposed API " + api
                            : active ? "SystemUI 已响应" : "等待响应");
                    scopeProbeReceived = true;
                    moduleProbeActive = active;
                    invalidScopeMask = active && result != null
                            ? result.getInt(INVALID_SCOPES, 0) : 0;
                    if (!active || invalidScopeMask == 0) {
                        lastAlertedInvalidMask = 0;
                        if (invalidScopeDialog != null && invalidScopeDialog.isShowing()) {
                            invalidScopeDialog.dismiss();
                        }
                    }
                    if (staleSystemUi) {
                        staleScopeRequired = true;
                        if (shouldBypassStaleScopeDialog()) {
                            if (staleScopeDialog != null && staleScopeDialog.isShowing()) {
                                staleScopeDialog.dismiss();
                            }
                            framework.setText((api > 0 ? "API " + api : "已响应")
                                    + " · 测试模式");
                        } else {
                            showStaleScopeDialog(null);
                        }
                    } else {
                        staleScopeRequired = false;
                        staleScopeRetriedFallback = false;
                        if (staleScopeDialog != null && staleScopeDialog.isShowing()) {
                            staleScopeDialog.dismiss();
                        }
                    }
                    updateScopeHealthUi(true);
                }
                if (result != null && result.containsKey(SHORTCUT_START_VALUE)) {
                    startShortcut = result.getString(SHORTCUT_START_VALUE);
                    endShortcut = result.getString(SHORTCUT_END_VALUE);
                    pictorialAvailable = result.getBoolean(SHORTCUT_PICTORIAL_AVAILABLE);
                }
                updateAppearance();
                refreshWallpaperPickerState();
                if (!presetHandledByBatch) {
                    reconcileThemePresetAfterControl(intent, getResultCode() == RESULT_OK && !anySaveFailed);
                }
                syncing = false;
            }
        }, null, RESULT_CANCELED, null, null);
    }

    private void updateScopeHealthUi(boolean allowDialog) {
        if (activationTagline == null) {
            return;
        }
        int modCheckedMask = effectivePerScope()
                ? (modificationScopes & ThemePreferences.ALL_MODIFICATION_SCOPES)
                : ThemePreferences.ALL_MODIFICATION_SCOPES;
        int checkedMask = modCheckedMask | ThemePreferences.THEME_LOCK_SCOPES_MASK;
        int totalCount = ThemePreferences.TOTAL_APP_SCOPE_COUNT;
        int checkedCount = Integer.bitCount(checkedMask);
        int effectiveInvalid = moduleProbeActive ? (checkedMask & invalidScopeMask) : 0;
        int invalidCount = Integer.bitCount(effectiveInvalid);
        activationTagline.setText(ThemePreferences.formatScopeHealthTagline(
                totalCount, checkedCount, scopeProbeReceived, moduleProbeActive, invalidCount));
        updateUnactivatedGuideUi();
        if (ThemePreferences.shouldAlertInvalidScopes(
                allowDialog, scopeProbeReceived, moduleProbeActive, effectiveInvalid, lastAlertedInvalidMask)
                && !(shouldBypassStaleScopeDialog() && staleScopeRequired)
                && (staleScopeDialog == null || !staleScopeDialog.isShowing())) {
            lastAlertedInvalidMask = effectiveInvalid;
            showInvalidScopeDialog(effectiveInvalid);
        }
    }

    private void showInvalidScopeDialog(int invalidMask) {
        if (isFinishing() || isDestroyed() || (invalidScopeDialog != null && invalidScopeDialog.isShowing())) {
            return;
        }
        String[] labels = restartScopeChoices().labels();
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < labels.length; i++) {
            if ((invalidMask & (1 << i)) != 0) {
                if (names.length() > 0) {
                    names.append('\n');
                }
                names.append("· ").append(labels[i]);
            }
        }
        if (names.length() == 0) {
            return;
        }
        invalidScopeDialog = new AlertDialog.Builder(this)
                .setTitle("存在无效作用域")
                .setMessage("以下已勾选的作用域注入无效（未安装、已停用或未成功注入）：\n\n" + names)
                .setPositiveButton("知道了", null)
                .show();
    }

    private boolean isPhoneInjectionConfirmed() {
        return preferences != null && preferences.getBoolean(PREF_PHONE_INJECTION_CONFIRMED, false);
    }

    private void markPhoneInjectionConfirmed() {
        if (preferences != null && !preferences.getBoolean(PREF_PHONE_INJECTION_CONFIRMED, false)) {
            preferences.edit().putBoolean(PREF_PHONE_INJECTION_CONFIRMED, true).apply();
        }
    }

    private void probePhoneInjection() {
        if (isFinishing() || isDestroyed() || isPhoneInjectionConfirmed()) {
            return;
        }
        Intent probe = new Intent(QUERY_PHONE).setPackage(PhoneSettingsBackgrounds.PACKAGE);
        sendOrderedBroadcast(probe, null, new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent response) {
                if (!isFinishing() && !isDestroyed() && getResultCode() == RESULT_OK) {
                    markPhoneInjectionConfirmed();
                }
            }
        }, null, RESULT_CANCELED, null, null);
    }

    private void showPhoneFirstRebootDialog(boolean otherScopesRestarted) {
        if (isFinishing() || isDestroyed()
                || (phoneFirstRebootDialog != null && phoneFirstRebootDialog.isShowing())
                || (staleScopeDialog != null && staleScopeDialog.isShowing())) {
            return;
        }
        phoneFirstRebootDialog = new AlertDialog.Builder(this)
                .setTitle("需要重启手机以注入电话服务")
                .setMessage(ThemePreferences.phoneFirstRebootDialogMessage(otherScopesRestarted))
                .setPositiveButton("知道了", null)
                .show();
    }

    private boolean detectAdbInstall() {
        try {
            PackageManager pm = getPackageManager();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                InstallSourceInfo info = pm.getInstallSourceInfo(getPackageName());
                if (info != null) {
                    String initiating = info.getInitiatingPackageName();
                    String installing = info.getInstallingPackageName();
                    if ("com.android.shell".equals(initiating)
                            || "com.android.shell".equals(installing)) {
                        return true;
                    }
                }
                return false;
            }
            @SuppressWarnings("deprecation")
            String installer = pm.getInstallerPackageName(getPackageName());
            ApplicationInfo ai = getApplicationInfo();
            boolean debuggable = ai != null && (ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            return installer == null && debuggable;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean isTestModeEnabled() {
        if (!BuildConfig.DEBUG) {
            return false;
        }
        if (preferences != null && preferences.contains(PREF_TEST_MODE)) {
            return preferences.getBoolean(PREF_TEST_MODE, false);
        }
        return adbInstalled;
    }

    private boolean isTestModeActive() {
        return BuildConfig.DEBUG && isTestModeEnabled();
    }

    private boolean shouldBypassStaleScopeDialog() {
        return isTestModeActive();
    }

    private boolean effectivePerScope() {
        return isTestModeActive() && appearance != null && appearance.perScope();
    }

    private void showStaleScopeDialog(String failureMessage) {
        if (isFinishing() || isDestroyed() || (staleScopeDialog != null && staleScopeDialog.isShowing())) {
            return;
        }
        String message = "检测到模块已更新，但系统界面等作用域仍在运行旧版代码。请先重启作用域以使新版本生效。";
        if (failureMessage != null && !failureMessage.isEmpty()) {
            message += "\n\n上次重启失败：" + failureMessage;
        }
        staleScopeDialog = new AlertDialog.Builder(this)
                .setTitle("模块已更新")
                .setMessage(message)
                .setCancelable(false)
                .setNegativeButton("退出", (dialog, which) -> finish())
                .setPositiveButton("重启作用域", (dialog, which) -> {
                    staleScopeRetriedFallback = false;
                    ScopeChoices choices = restartScopeChoices();
                    boolean[] selected = new boolean[choices.labels().length];
                    Arrays.fill(selected, true);
                    restartScopes(choices.packages(), selected);
                })
                .show();
    }

    private void updateCustomIconStyleSelectorUi() {
        if (customIconStyleSelector == null) {
            return;
        }
        boolean enabled = ThemePreferences.readThirdPartyIconRemoveBg(this);
        if (!enabled) {
            customIconStyleSelector.value.setText("已关闭");
            if (customIconStyleSelector.note != null) {
                customIconStyleSelector.note.setText("点击配置第三方图标去底、高光与渐变");
            }
            return;
        }
        String rules = ThemePreferences.iconRules(this);
        int ruleCount = rules.isEmpty() ? 0 : rules.split(",").length;
        customIconStyleSelector.value.setText(ruleCount > 0 ? ruleCount + " 项微调" : "已开启");
        if (customIconStyleSelector.note != null) {
            customIconStyleSelector.note.setText("当前：" + customIconStyleSummary());
        }
    }

    private String customIconStyleSummary() {
        if (!ThemePreferences.readThirdPartyIconRemoveBg(this)) {
            return "已关闭";
        }
        int tint = ThemePreferences.readThirdPartyIconTint(this);
        StringBuilder sb = new StringBuilder("去底");
        if ((tint & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0) {
            sb.append(" · 高光");
        }
        if ((tint & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0) {
            sb.append(" · 渐变");
        }
        return sb.toString();
    }

    private LinearLayout buildIconCustomStylePage() {
        LinearLayout page = ui.column();
        page.setPadding(dp(16), dp(4), dp(16), dp(12) + navBarInset);

        LinearLayout masterCard = ui.group(page);
        cardGroups.add(masterCard);
        customIconMasterSwitch = switchRow(masterCard, "启用自定义图标样式",
                "关闭后恢复第三方图标原样，不影响主题图标", false,
                this::onCustomIconMasterToggled);

        LinearLayout searchCard = ui.group(page);
        cardGroups.add(searchCard);
        LinearLayout searchRow = ui.horizontal();
        searchRow.setPadding(dp(8), dp(2), dp(4), dp(2));
        searchRow.setMinimumHeight(dp(42));

        TextView searchIcon = ui.text("⌕", 18, ui.secondary);
        searchIcon.setPadding(0, 0, dp(8), 0);
        searchRow.addView(searchIcon);

        customIconSearchInput = new EditText(this);
        customIconSearchInput.setHint("搜索应用名 / 包名");
        customIconSearchInput.setSingleLine(true);
        customIconSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        customIconSearchInput.setBackground(null);
        customIconSearchInput.setTextSize(14.5f);
        customIconSearchInput.setTextColor(ui.primary);
        customIconSearchInput.setHintTextColor(ui.secondary);
        customIconSearchInput.setPadding(0, dp(6), dp(4), dp(6));
        customIconSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (customIconSearchClear != null) {
                    customIconSearchClear.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
                filterCustomIconApps();
            }
        });
        searchRow.addView(customIconSearchInput, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView clearBtn = ui.text("✕", 14, ui.secondary);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        clearBtn.setVisibility(View.GONE);
        clearBtn.setOnClickListener(v -> customIconSearchInput.setText(""));
        customIconSearchClear = clearBtn;
        searchRow.addView(clearBtn);
        searchCard.addView(searchRow);

        customIconListCard = ui.group(page);
        cardGroups.add(customIconListCard);
        LinearLayout.LayoutParams listCardLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        listCardLp.topMargin = dp(2);
        listCardLp.bottomMargin = dp(4);
        customIconListCard.setLayoutParams(listCardLp);
        customIconListCard.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout headerRow = ui.horizontal();
        headerRow.setPadding(dp(4), dp(4), dp(2), dp(8));
        LinearLayout headerLeft = ui.column();
        LinearLayout headerTitleLine = ui.horizontal();
        headerTitleLine.setGravity(Gravity.CENTER_VERTICAL);
        customIconHeaderTitle = ui.text("全选", 15, ui.primary);
        customIconHeaderTitle.setTypeface(null, Typeface.BOLD);
        headerTitleLine.addView(customIconHeaderTitle);

        customIconChecksToggle = ui.text("收起 ›", 11.5f, ui.accent);
        customIconChecksToggle.setSingleLine(true);
        customIconChecksToggle.setPadding(dp(8), dp(2), dp(8), dp(2));
        customIconChecksToggle.setBackground(ui.shape((ui.accent & 0x00ffffff) | 0x1e000000, 10));
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(-2, -2);
        toggleLp.setMarginStart(dp(8));
        headerTitleLine.addView(customIconChecksToggle, toggleLp);
        customIconChecksToggle.setOnClickListener(v -> {
            customIconChecksCollapsed = !customIconChecksCollapsed;
            if (preferences != null) {
                preferences.edit().putBoolean(PREF_CUSTOM_ICON_CHECKS_COLLAPSED, customIconChecksCollapsed).apply();
            }
            applyCustomIconChecksCollapsedState();
        });
        headerLeft.addView(headerTitleLine);

        customIconScanStatus = ui.text("防误伤 · 自动跳过原画图标", 11.5f, ui.secondary);
        customIconScanStatus.setPadding(0, dp(2), 0, 0);
        customIconScanStatus.setSingleLine(true);
        customIconScanStatus.setEllipsize(TextUtils.TruncateAt.END);
        headerLeft.addView(customIconScanStatus);
        headerRow.addView(headerLeft, new LinearLayout.LayoutParams(0, -2, 1f));

        selectAllBgBox = new TriStateCheckBox(this);
        selectAllGlossBox = new TriStateCheckBox(this);
        selectAllGradientBox = new TriStateCheckBox(this);
        customIconHeaderChecks = ui.horizontal();
        customIconHeaderChecks.addView(buildHeaderCheckColumn("去底", selectAllBgBox, () -> toggleSelectAllColumn(0)));
        customIconHeaderChecks.addView(buildHeaderCheckColumn("高光", selectAllGlossBox, () -> toggleSelectAllColumn(1)));
        customIconHeaderChecks.addView(buildHeaderCheckColumn("渐变", selectAllGradientBox, () -> toggleSelectAllColumn(2)));
        headerRow.addView(customIconHeaderChecks);
        customIconListCard.addView(headerRow);
        customIconListCard.addView(ui.divider(0));
        applyCustomIconChecksCollapsedState();

        customIconListView = new ListView(this);
        customIconListView.setDivider(new ColorDrawable(ui.divider));
        customIconListView.setDividerHeight(Math.max(1, Math.round(ui.dpF(0.6f))));
        customIconListView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        customIconListView.setClipToPadding(false);
        customIconListView.setPadding(0, dp(2), 0, dp(6));
        customIconListView.setVerticalScrollBarEnabled(false);
        customIconAdapter = new CustomIconStyleAdapter();
        customIconListView.setAdapter(customIconAdapter);
        customIconListCard.addView(customIconListView, new LinearLayout.LayoutParams(-1, 0, 1f));

        return page;
    }

    private void applyCustomIconChecksCollapsedState() {
        if (customIconHeaderTitle != null) {
            customIconHeaderTitle.setText(customIconChecksCollapsed ? "应用列表" : "全选");
        }
        if (customIconChecksToggle != null) {
            customIconChecksToggle.setText(customIconChecksCollapsed ? "‹ 展开勾选" : "收起 ›");
            customIconChecksToggle.setContentDescription(customIconChecksCollapsed ? "展开勾选项" : "收起勾选项");
        }
        if (customIconHeaderChecks != null) {
            customIconHeaderChecks.setVisibility(customIconChecksCollapsed ? View.GONE : View.VISIBLE);
        }
        if (customIconAdapter != null) {
            customIconAdapter.notifyDataSetChanged();
        }
    }

    private LinearLayout buildHeaderCheckColumn(String label, TriStateCheckBox box, Runnable onTap) {
        LinearLayout col = ui.column();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(dp(48), -2));
        col.setBackground(ui.ripple(10));
        col.setPadding(0, dp(2), 0, dp(2));
        TextView titleView = ui.text(label, 11.5f, ui.secondary);
        titleView.setGravity(Gravity.CENTER);
        col.addView(titleView);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        boxLp.topMargin = dp(4);
        col.addView(box, boxLp);
        col.setOnClickListener(v -> onTap.run());
        return col;
    }

    private void onEnterIconCustomStylePage() {
        rowIcons.evictAll();
        syncing = true;
        if (customIconMasterSwitch != null) {
            customIconMasterSwitch.setChecked(ThemePreferences.readThirdPartyIconRemoveBg(this));
        }
        syncing = false;
        updateCustomIconListCardState();
        String currentPackFp = GlobalIconStyle.currentIconPackProfile(this).fingerprint;
        if (!currentPackFp.equals(customIconLoadedFingerprint)) {
            customIconAppsLoaded = false;
        }
        if (!customIconAppsLoaded && !customIconAppsLoading) {
            loadCustomIconAppsAsync();
        } else if (customIconAppsLoaded) {
            applySavedRulesToCustomIconEntries();
            filterCustomIconApps();
        }
    }

    private void updateCustomIconListCardState() {
        if (customIconListCard != null && customIconMasterSwitch != null) {
            customIconMasterSwitch.setEnabled(!waiting);
            customIconListCard.setAlpha(customIconMasterSwitch.isChecked() ? 1f : 0.55f);
            if (customIconAdapter != null) customIconAdapter.notifyDataSetChanged();
        }
    }

    private boolean canEditIcons() {
        return !waiting && customIconMasterSwitch.isChecked();
    }

    private void onCustomIconMasterToggled(boolean checked) {
        updateCustomIconListCardState();
        if (customIconDirty) {
            flushCustomIconStyleSave();
            return;
        }
        sendControl(controlIntent().putExtra(THIRD_PARTY_ICON_REMOVE_BG, checked),
                "正在保存自定义图标样式总开关…");
    }

    private void loadCustomIconAppsAsync() {
        customIconAppsLoading = true;
        final int gen = ++customIconLoadGen;
        final String scanPackFingerprint = GlobalIconStyle.currentIconPackProfile(this).fingerprint;
        customIconLoadingFingerprint = scanPackFingerprint;
        final Context appContext = getApplicationContext();
        if (customIconScanStatus != null) {
            customIconScanStatus.setText("正在扫描第三方应用与防误伤列表…");
        }
        try {
            new Thread(() -> {
                List<CustomIconAppEntry> loaded = new ArrayList<>();
                boolean scanFailed = false;
                try {
                    PackageManager pm = appContext.getPackageManager();
                    Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    java.util.Map<String, ResolveInfo> unique = new java.util.LinkedHashMap<>();
                    for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                        if (info.activityInfo == null || info.activityInfo.applicationInfo == null) continue;
                        ApplicationInfo ai = info.activityInfo.applicationInfo;
                        if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                                || appContext.getPackageName().equals(ai.packageName)) {
                            continue;
                        }
                        unique.putIfAbsent(ai.packageName, info);
                    }
                    java.util.Set<String> adapted = GlobalIconStyle.loadAdaptedThemeIconNames(appContext);
                    loaded = new ArrayList<>(unique.size());
                    for (var item : unique.entrySet()) {
                        String pkg = item.getKey();
                        ResolveInfo info = item.getValue();
                        CharSequence cs = info.loadLabel(pm);
                        String label = cs == null ? pkg : cs.toString().trim();
                        Drawable icon = null;
                        if (GlobalIconStyle.isAdaptedThemeTarget(adapted, pkg, info.activityInfo.name)) continue;
                        boolean safeAuto = false, canForce = false;
                        try {
                            icon = iconPreview.loadRawAppIcon(pm, info);
                            canForce = GlobalIconStyle.canExtract(icon, IconMatte.FORCE);
                            safeAuto = GlobalIconStyle.canAutoRemoveBackground(icon);
                        } catch (RuntimeException ignored) {
                        }
                        loaded.add(new CustomIconAppEntry(pkg, label.isEmpty() ? pkg : label, icon, safeAuto, canForce));
                    }
                    java.text.Collator collator = java.text.Collator.getInstance();
                    loaded.sort((a, b) -> {
                        int cmp = collator.compare(a.label, b.label);
                        return cmp != 0 ? cmp : a.pkg.compareTo(b.pkg);
                    });
                } catch (RuntimeException | Error error) {
                    scanFailed = true;
                    RuntimeLogStore.logApp(appContext, "Icons", "Custom icon scan failed: " + error.getMessage());
                }
                final List<CustomIconAppEntry> result = loaded;
                final boolean failed = scanFailed;
                runOnUiThread(() -> {
                    if (gen == customIconLoadGen) {
                        customIconAppsLoading = false;
                    }
                    if (isFinishing() || isDestroyed() || gen != customIconLoadGen) {
                        return;
                    }
                    if (failed) {
                        if (customIconScanStatus != null) {
                            customIconScanStatus.setText("扫描第三方应用失败，请稍后重试");
                        }
                        return;
                    }
                    customIconAllApps.clear();
                    customIconAllApps.addAll(result);
                    customIconLoadedFingerprint = scanPackFingerprint;
                    customIconAppsLoaded = true;
                    applySavedRulesToCustomIconEntries();
                    filterCustomIconApps();
                });
            }, "ng-icon-style-scan").start();
        } catch (Throwable error) {
            if (gen == customIconLoadGen) {
                customIconAppsLoading = false;
            }
        }
    }

    private void applySavedRulesToCustomIconEntries() {
        String savedRules = ThemePreferences.iconRules(this);
        int globalTint = ThemePreferences.readThirdPartyIconTint(this);
        customGlobalTint = globalTint;
        int safeCount = 0;
        for (CustomIconAppEntry e : customIconAllApps) {
            if (e.safeAutoBg) safeCount++;
            int mode = IconMatte.mode(savedRules, e.pkg);
            e.edited = false;
            e.bgOn = (mode == IconMatte.FORCE && e.canForce) || (mode == IconMatte.AUTO && e.safeAutoBg);
            boolean explicitFx = IconMatte.hasExplicitEffect(savedRules, e.pkg);
            int fx = IconMatte.effectMask(savedRules, e.pkg, globalTint);
            if (e.bgOn || explicitFx) {
                e.glossOn = (fx & ThemePreferences.THIRD_PARTY_ICON_TINT_GLOSS) != 0;
                e.gradientOn = (fx & ThemePreferences.THIRD_PARTY_ICON_TINT_GRADIENT) != 0;
            } else {
                e.glossOn = false;
                e.gradientOn = false;
            }
        }
        if (customIconScanStatus != null) {
            customIconScanStatus.setText("自动去底 " + safeCount + "/" + customIconAllApps.size() + " · 全选限筛选内安全项，点图标预览");
        }
    }

    private void filterCustomIconApps() {
        String kw = customIconSearchInput == null ? ""
                : customIconSearchInput.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        customIconFilteredApps.clear();
        for (CustomIconAppEntry e : customIconAllApps) {
            if (kw.isEmpty()
                    || e.label.toLowerCase(java.util.Locale.ROOT).contains(kw)
                    || e.pkg.toLowerCase(java.util.Locale.ROOT).contains(kw)) {
                customIconFilteredApps.add(e);
            }
        }
        if (customIconAdapter != null) {
            customIconAdapter.notifyDataSetChanged();
        }
        refreshSelectAllTriStates();
    }

    private void refreshSelectAllTriStates() {
        if (selectAllBgBox == null) return;
        int safeTotal = 0, safeBgOn = 0;
        int fxPoolTotal = 0, poolGlossOn = 0;
        int poolGradOn = 0;
        for (CustomIconAppEntry e : customIconFilteredApps) {
            if (e.safeAutoBg) {
                safeTotal++;
                if (e.bgOn) safeBgOn++;
            }
            if (e.safeAutoBg || e.bgOn) {
                fxPoolTotal++;
                if (e.glossOn) poolGlossOn++;
                if (e.gradientOn) poolGradOn++;
            }
        }
        selectAllBgBox.setTriState(computeTriState(safeBgOn, safeTotal));
        selectAllGlossBox.setTriState(computeTriState(poolGlossOn, fxPoolTotal));
        selectAllGradientBox.setTriState(computeTriState(poolGradOn, fxPoolTotal));
    }

    private static int computeTriState(int eligibleChecked, int eligibleTotal) {
        if (eligibleChecked == 0) return TriStateCheckBox.STATE_UNCHECKED;
        if (eligibleTotal > 0 && eligibleChecked >= eligibleTotal) return TriStateCheckBox.STATE_CHECKED;
        return TriStateCheckBox.STATE_INDETERMINATE;
    }

    private void toggleSelectAllColumn(int col) {
        if (!canEditIcons() || !customIconAppsLoaded || customIconFilteredApps.isEmpty()) return;
        TriStateCheckBox headerBox = col == 0 ? selectAllBgBox
                : col == 1 ? selectAllGlossBox : selectAllGradientBox;
        boolean targetOn = headerBox.getTriState() != TriStateCheckBox.STATE_CHECKED;
        if (col != 0 && customIconSearchInput.getText().toString().trim().isEmpty()) {
            customGlobalTint = targetOn ? customGlobalTint | col : customGlobalTint & ~col;
        }
        for (CustomIconAppEntry e : customIconFilteredApps) {
            if (!e.safeAutoBg && (col == 0 || !e.bgOn)) continue;
            if (col == 0) e.bgOn = targetOn;
            else if (col == 1) e.glossOn = targetOn;
            else e.gradientOn = targetOn;
            e.edited = true;
        }
        customIconAdapter.notifyDataSetChanged();
        refreshSelectAllTriStates();
        scheduleCustomIconStyleSave();
    }

    private void scheduleCustomIconStyleSave() {
        customIconDirty = true;
        if (pendingCustomIconSave != null) {
            customIconSaveHandler.removeCallbacks(pendingCustomIconSave);
        }
        pendingCustomIconSave = () -> {
            pendingCustomIconSave = null;
            if (!isDestroyed() && customIconDirty) {
                boolean masterOn = customIconMasterSwitch != null
                        ? customIconMasterSwitch.isChecked()
                        : ThemePreferences.readThirdPartyIconRemoveBg(this);
                saveCustomIconStyleNow(masterOn);
            }
        };
        customIconSaveHandler.postDelayed(pendingCustomIconSave, 450L);
    }

    private void flushCustomIconStyleSave() {
        if (pendingCustomIconSave != null) {
            customIconSaveHandler.removeCallbacks(pendingCustomIconSave);
            pendingCustomIconSave = null;
        }
        if (customIconDirty && customIconAppsLoaded) {
            boolean masterOn = customIconMasterSwitch != null
                    ? customIconMasterSwitch.isChecked()
                    : ThemePreferences.readThirdPartyIconRemoveBg(this);
            saveCustomIconStyleNow(masterOn);
        }
    }

    private void saveCustomIconStyleNow(boolean masterOn) {
        if (waiting) {
            scheduleCustomIconStyleSave();
            return;
        }
        customIconDirty = false;
        int globalTint = customGlobalTint;
        java.util.Map<String, String> rules = new java.util.LinkedHashMap<>();
        for (String rule : ThemePreferences.iconRules(this).split(",")) {
            int sep = rule.indexOf('=');
            if (sep > 0) rules.put(rule.substring(0, sep), rule);
        }
        for (CustomIconAppEntry e : customIconAllApps) {
            if (!e.edited) continue;
            rules.remove(e.pkg);
            if (e.safeAutoBg && e.bgOn && e.fx() == globalTint) continue;
            if (!e.safeAutoBg && !e.bgOn && e.fx() == 0) continue;
            rules.put(e.pkg, e.pkg + "=" + e.mode() + "." + e.fx());
        }
        Intent intent = controlIntent()
                .putExtra(THIRD_PARTY_ICON_REMOVE_BG, masterOn)
                .putExtra(THIRD_PARTY_ICON_TINT, globalTint)
                .putExtra(ICON_RULES, String.join(",", rules.values()));
        sendControl(intent, "正在保存自定义图标样式…");
    }

    private void hideSoftKeyboard(View target) {
        if (target == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(target.getWindowToken(), 0);
        }
    }

    private static final class CustomIconAppEntry {
        final String pkg;
        final String label;
        final Drawable icon;
        final boolean safeAutoBg, canForce;
        boolean edited;

        int mode() { return bgOn ? (safeAutoBg ? IconMatte.AUTO : IconMatte.FORCE) : IconMatte.KEEP; }
        int fx() { return (glossOn ? 1 : 0) | (gradientOn ? 2 : 0); }
        boolean bgOn;
        boolean glossOn;
        boolean gradientOn;

        CustomIconAppEntry(String pkg, String label, Drawable icon, boolean safeAutoBg, boolean canForce) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.safeAutoBg = safeAutoBg;
            this.canForce = safeAutoBg || canForce;
        }
    }

    private final class TriStateCheckBox extends View {
        static final int STATE_UNCHECKED = 0;
        static final int STATE_INDETERMINATE = 1;
        static final int STATE_CHECKED = 2;

        private int state = STATE_UNCHECKED;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF boxRect = new RectF();
        private final Path checkPath = new Path();

        TriStateCheckBox(Context ctx) {
            super(ctx);
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(ui.dpF(1.7f));
            markPaint.setStyle(Paint.Style.STROKE);
            markPaint.setStrokeCap(Paint.Cap.ROUND);
            markPaint.setStrokeJoin(Paint.Join.ROUND);
            markPaint.setStrokeWidth(ui.dpF(2.1f));
            markPaint.setColor(Color.WHITE);
        }

        int getTriState() {
            return state;
        }

        void setTriState(int next) {
            if (state != next) {
                state = next;
                invalidate();
            }
        }

        void setCheckedState(boolean checked) {
            setTriState(checked ? STATE_CHECKED : STATE_UNCHECKED);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float size = Math.min(w, h) - ui.dpF(2f);
            if (size <= 2f) return;
            float left = (w - size) * 0.5f;
            float top = (h - size) * 0.5f;
            float r = ui.dpF(5.5f);
            boxRect.set(left, top, left + size, top + size);
            if (state == STATE_UNCHECKED) {
                int border = (ui.secondary & 0x00ffffff) | (ui.dark ? 0x88000000 : 0x77000000);
                strokePaint.setColor(border);
                canvas.drawRoundRect(boxRect, r, r, strokePaint);
            } else {
                fillPaint.setColor(ui.accent);
                canvas.drawRoundRect(boxRect, r, r, fillPaint);
                if (state == STATE_INDETERMINATE) {
                    float y = top + size * 0.5f;
                    canvas.drawLine(left + size * 0.27f, y, left + size * 0.73f, y, markPaint);
                } else {
                    checkPath.reset();
                    checkPath.moveTo(left + size * 0.24f, top + size * 0.52f);
                    checkPath.lineTo(left + size * 0.43f, top + size * 0.71f);
                    checkPath.lineTo(left + size * 0.76f, top + size * 0.32f);
                    canvas.drawPath(checkPath, markPaint);
                }
            }
        }
    }

    private final class CustomIconStyleAdapter extends BaseAdapter {
        private final class RowHolder {
            final ImageView icon;
            final TextView name;
            final TextView safeTag;
            final TextView pkg;
            final TriStateCheckBox bgBox;
            final TriStateCheckBox glossBox;
            final TriStateCheckBox gradBox;
            final FrameLayout bgHit;
            final FrameLayout glossHit;
            final FrameLayout gradHit;
            final LinearLayout checksGroup;

            RowHolder(ImageView icon, TextView name, TextView safeTag, TextView pkg,
                    TriStateCheckBox bgBox, TriStateCheckBox glossBox, TriStateCheckBox gradBox,
                    FrameLayout bgHit, FrameLayout glossHit, FrameLayout gradHit,
                    LinearLayout checksGroup) {
                this.icon = icon;
                this.name = name;
                this.safeTag = safeTag;
                this.pkg = pkg;
                this.bgBox = bgBox;
                this.glossBox = glossBox;
                this.gradBox = gradBox;
                this.bgHit = bgHit;
                this.glossHit = glossHit;
                this.gradHit = gradHit;
                this.checksGroup = checksGroup;
            }
        }

        @Override public int getCount() { return customIconFilteredApps.size(); }
        @Override public Object getItem(int position) { return customIconFilteredApps.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            RowHolder h;
            if (convertView == null) {
                LinearLayout row = ui.horizontal();
                row.setPadding(dp(4), dp(8), dp(2), dp(8));
                row.setMinimumHeight(dp(58));

                ImageView iconView = new ImageView(ControlActivity.this);
                iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                float iconRadius = ui.dpF(9f);
                iconView.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), iconRadius);
                    }
                });
                iconView.setClipToOutline(true);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(38), dp(38));
                iconLp.setMarginEnd(dp(11));
                row.addView(iconView, iconLp);

                LinearLayout texts = ui.column();
                LinearLayout titleLine = ui.horizontal();
                TextView nameView = ui.text("", 14.5f, ui.primary);
                nameView.setSingleLine(true);
                nameView.setEllipsize(TextUtils.TruncateAt.END);
                titleLine.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView safeTag = ui.text("原画", 10.5f, ui.secondary);
                safeTag.setPadding(dp(5), dp(1), dp(5), dp(1));
                safeTag.setBackground(ui.shape((ui.secondary & 0x00ffffff) | 0x22000000, 6));
                LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-2, -2);
                tagLp.setMarginStart(dp(6));
                titleLine.addView(safeTag, tagLp);
                texts.addView(titleLine);

                TextView pkgView = ui.text("", 11.5f, ui.secondary);
                pkgView.setSingleLine(true);
                pkgView.setEllipsize(TextUtils.TruncateAt.END);
                pkgView.setPadding(0, dp(2), 0, 0);
                texts.addView(pkgView);
                row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

                TriStateCheckBox bgBox = new TriStateCheckBox(ControlActivity.this);
                TriStateCheckBox glossBox = new TriStateCheckBox(ControlActivity.this);
                TriStateCheckBox gradBox = new TriStateCheckBox(ControlActivity.this);
                FrameLayout bgHit = wrapRowCheckBox(bgBox);
                FrameLayout glossHit = wrapRowCheckBox(glossBox);
                FrameLayout gradHit = wrapRowCheckBox(gradBox);
                LinearLayout checksGroup = ui.horizontal();
                checksGroup.addView(bgHit);
                checksGroup.addView(glossHit);
                checksGroup.addView(gradHit);
                row.addView(checksGroup);

                h = new RowHolder(iconView, nameView, safeTag, pkgView,
                        bgBox, glossBox, gradBox, bgHit, glossHit, gradHit, checksGroup);
                row.setTag(h);
                convertView = row;
            } else {
                h = (RowHolder) convertView.getTag();
            }

            CustomIconAppEntry e = customIconFilteredApps.get(position);
            h.checksGroup.setVisibility(customIconChecksCollapsed ? View.GONE : View.VISIBLE);
            boolean master = customIconMasterSwitch.isChecked();
            String packFp = (iconPreview.themeAssets != null) ? iconPreview.themeAssets.packFingerprint : "";
            String key = packFp + ":" + e.pkg + ":" + master + ":" + e.mode() + ":" + e.fx()
                    + ":" + iconPreview.style + ":" + iconPreview.radiusDelta
                    + ":" + Math.round(iconPreview.crop * 100f) + ":" + Math.round(iconPreview.scale * 100f)
                    + ":" + iconPreview.glossStrength + ":" + iconPreview.gradientStrength + ":" + iconPreview.gradientHue;
            Bitmap thumb = rowIcons.get(key);
            if (thumb == null && e.icon != null) {
                try {
                    Bitmap raw = iconPreview.drawableToBitmap(e.icon, 240);
                    thumb = GlobalIconStyle.renderPreviewThirdPartyIcon(ControlActivity.this,
                            iconPreview.themeAssets, raw, e.icon, iconPreview.style, iconPreview.radiusDelta,
                            iconPreview.crop, iconPreview.scale, master, e.mode(), e.fx(), e.fx() != 0,
                            iconPreview.glossStrength, iconPreview.gradientStrength, iconPreview.gradientHue);
                    if (thumb != null) rowIcons.put(key, thumb);
                } catch (RuntimeException ignored) {
                }
            }
            if (thumb != null) h.icon.setImageBitmap(thumb);
            else h.icon.setImageDrawable(e.icon);
            h.icon.setOnClickListener(v -> {
                if (!canEditIcons() || e.icon == null) return;
                flushCustomIconStyleSave();
                iconPreview.pinSample(e.pkg, e.label, e.icon);
                navigate(ICON_PAGE);
            });
            h.safeTag.setText(!e.canForce ? "无法去底" : e.bgOn ? "强制去底" : "原画");
            h.bgHit.setAlpha(e.canForce ? 1f : .4f);
            h.name.setText(e.label);
            h.safeTag.setVisibility(e.safeAutoBg ? View.GONE : View.VISIBLE);
            h.pkg.setText(e.pkg);
            h.bgBox.setCheckedState(e.bgOn);
            h.glossBox.setCheckedState(e.glossOn);
            h.gradBox.setCheckedState(e.gradientOn);

            h.bgHit.setOnClickListener(v -> {
                if (!canEditIcons()) return;
                if (!e.canForce) {
                    Toast.makeText(ControlActivity.this, "无法提取前景，已保留原画", Toast.LENGTH_SHORT).show();
                    return;
                }
                e.edited = true;
                e.bgOn = !e.bgOn;
                h.bgBox.setCheckedState(e.bgOn);
                notifyDataSetChanged();
                refreshSelectAllTriStates();
                scheduleCustomIconStyleSave();
            });
            h.glossHit.setOnClickListener(v -> {
                if (!canEditIcons()) return;
                e.edited = true;
                e.glossOn = !e.glossOn;
                h.glossBox.setCheckedState(e.glossOn);
                notifyDataSetChanged();
                refreshSelectAllTriStates();
                scheduleCustomIconStyleSave();
            });
            h.gradHit.setOnClickListener(v -> {
                if (!canEditIcons()) return;
                e.edited = true;
                e.gradientOn = !e.gradientOn;
                h.gradBox.setCheckedState(e.gradientOn);
                notifyDataSetChanged();
                refreshSelectAllTriStates();
                scheduleCustomIconStyleSave();
            });
            return convertView;
        }

        private FrameLayout wrapRowCheckBox(TriStateCheckBox box) {
            FrameLayout hit = new FrameLayout(ControlActivity.this);
            hit.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(42)));
            hit.setBackground(ui.ripple(10));
            hit.addView(box, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            return hit;
        }
    }

    private static int thirdPartyRadiusIndex(int radiusDelta) {
        int best = 0;
        int bestDiff = Math.abs(THIRD_PARTY_RADIUS_VALUES[0] - radiusDelta);
        for (int i = 1; i < THIRD_PARTY_RADIUS_VALUES.length; i++) {
            int diff = Math.abs(THIRD_PARTY_RADIUS_VALUES[i] - radiusDelta);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private static int thirdPartyCropIndex(float crop) {
        int best = 0;
        float bestDiff = Math.abs(THIRD_PARTY_CROP_VALUES[0] - crop);
        for (int i = 1; i < THIRD_PARTY_CROP_VALUES.length; i++) {
            float diff = Math.abs(THIRD_PARTY_CROP_VALUES[i] - crop);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private static int thirdPartyScaleIndex(float scale) {
        int best = 0;
        float bestDiff = Math.abs(THIRD_PARTY_SCALE_VALUES[0] - scale);
        for (int i = 1; i < THIRD_PARTY_SCALE_VALUES.length; i++) {
            float diff = Math.abs(THIRD_PARTY_SCALE_VALUES[i] - scale);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private static int qsCornerIndex(int radiusDp) {
        for (int i = 0; i < QS_CORNER_VALUES.length; i++) {
            if (QS_CORNER_VALUES[i] == radiusDp) {
                return i;
            }
        }
        return 0;
    }

    private static String qsCornerLabel(int radiusDp) {
        for (int i = 0; i < QS_CORNER_VALUES.length; i++) {
            if (QS_CORNER_VALUES[i] == radiusDp) {
                return QS_CORNER_CHOICES[i];
            }
        }
        return radiusDp <= 0 ? QS_CORNER_CHOICES[0] : radiusDp + "dp";
    }

    private static void updateOption(Switch toggle, Boolean saved) {
        if (saved != null) {
            toggle.setChecked(saved);
        }
    }

    private record TabHolder(LinearLayout container, ImageView icon, TextView label) {
    }

    private record SelectorHolder(View wrapper, View row, TextView value, TextView note) {
    }

    private final class TriStateCheckView extends View {
        static final int STATE_NONE = 0;
        static final int STATE_PARTIAL = 1;
        static final int STATE_ALL = 2;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF boxRect = new RectF();
        private final Path checkPath = new Path();
        private int state = STATE_NONE;

        TriStateCheckView() {
            super(ControlActivity.this);
            setClickable(true);
            setFocusable(true);
            setBackground(ui.ripple(10));
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            glyphPaint.setStyle(Paint.Style.STROKE);
            glyphPaint.setStrokeCap(Paint.Cap.ROUND);
            glyphPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        int getState() {
            return state;
        }

        void setState(int nextState) {
            if (state != nextState) {
                state = nextState;
                setContentDescription(switch (state) {
                    case STATE_ALL -> "取消全选（当前全选）";
                    case STATE_PARTIAL -> "全选（当前部分选）";
                    default -> "全选（当前全不选）";
                });
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float box = 20f * density;
            float radius = 6f * density;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float half = box * 0.5f;

            if (state == STATE_NONE) {
                float stroke = 1.8f * density;
                strokePaint.setStrokeWidth(stroke);
                strokePaint.setColor(ui.secondary);
                float inset = stroke * 0.5f;
                boxRect.set(cx - half + inset, cy - half + inset, cx + half - inset, cy + half - inset);
                canvas.drawRoundRect(boxRect, radius - inset * 0.5f, radius - inset * 0.5f, strokePaint);
                return;
            }

            fillPaint.setColor(ui.accent);
            boxRect.set(cx - half, cy - half, cx + half, cy + half);
            canvas.drawRoundRect(boxRect, radius, radius, fillPaint);

            glyphPaint.setStrokeWidth(2.1f * density);
            glyphPaint.setColor(Color.luminance(ui.accent) > 0.72f ? 0xff191c2e : Color.WHITE);
            if (state == STATE_PARTIAL) {
                float barHalf = box * 0.25f;
                canvas.drawLine(cx - barHalf, cy, cx + barHalf, cy, glyphPaint);
            } else {
                checkPath.reset();
                checkPath.moveTo(cx - box * 0.26f, cy + box * 0.01f);
                checkPath.lineTo(cx - box * 0.06f, cy + box * 0.21f);
                checkPath.lineTo(cx + box * 0.27f, cy - box * 0.19f);
                canvas.drawPath(checkPath, glyphPaint);
            }
        }
    }

    private final class ExpandableMultiSelect {
        private static final int MAX_VISIBLE_ROWS = 5;

        final ViewGroup wrapper;
        final View row;
        final TextView value;
        final ImageView arrow;
        final TriStateCheckView selectAllIndicator;
        final LinearLayout drawer;
        final LinearLayout list;
        final ScrollView scroller;
        final GradientDrawable scrollThumb = new GradientDrawable();
        final GradientDrawable scrollTrack = new GradientDrawable();
        final TextView cancelButton;
        final TextView confirmButton;
        final List<Switch> itemSwitches = new ArrayList<>();
        boolean open;
        boolean showingSelectAll;
        CharSequence collapsedValue = "";
        boolean[] checked;
        boolean[] itemEnabled;
        Predicate<boolean[]> confirmAction;

        ExpandableMultiSelect(ViewGroup wrapper, View row, TextView value, FrameLayout endSlot, ImageView arrow) {
            this.wrapper = wrapper;
            this.row = row;
            this.value = value;
            this.arrow = arrow;

            selectAllIndicator = new TriStateCheckView();
            selectAllIndicator.setVisibility(View.GONE);
            endSlot.addView(selectAllIndicator, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));

            drawer = ui.column();
            drawer.setVisibility(View.GONE);
            drawer.setPadding(dp(4), 0, dp(4), dp(4));
            drawer.addView(ui.divider(10));

            list = ui.column();
            scroller = new ScrollView(ControlActivity.this) {
                private float previousY;

                @Override
                protected void onMeasure(int widthSpec, int heightSpec) {
                    super.onMeasure(widthSpec, heightSpec);
                    if (list.getChildCount() > MAX_VISIBLE_ROWS) {
                        int height = 0;
                        for (int i = 0; i < MAX_VISIBLE_ROWS; i++) {
                            height += list.getChildAt(i).getMeasuredHeight();
                        }
                        setMeasuredDimension(getMeasuredWidthAndState(), height);
                    }
                }

                @Override
                public boolean dispatchTouchEvent(MotionEvent event) {
                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN -> {
                            previousY = event.getY();
                            getParent().requestDisallowInterceptTouchEvent(
                                    canScrollVertically(1) || canScrollVertically(-1));
                        }
                        case MotionEvent.ACTION_MOVE -> {
                            float y = event.getY();
                            if (y != previousY) {
                                getParent().requestDisallowInterceptTouchEvent(
                                        canScrollVertically(y < previousY ? 1 : -1));
                            }
                            previousY = y;
                        }
                        default -> { }
                    }
                    return super.dispatchTouchEvent(event);
                }
            };
            int barWidth = dp(4);
            scroller.setVerticalScrollBarEnabled(false);
            scroller.setScrollbarFadingEnabled(false);
            scroller.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
            scroller.setScrollBarSize(barWidth);
            scrollThumb.setCornerRadius(barWidth / 2f);
            scrollThumb.setSize(barWidth, dp(24));
            scrollTrack.setCornerRadius(barWidth / 2f);
            scrollTrack.setSize(barWidth, 0);
            scroller.setVerticalScrollbarThumbDrawable(scrollThumb);
            scroller.setVerticalScrollbarTrackDrawable(scrollTrack);
            scroller.addView(list, new FrameLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams scrollPlacement = new LinearLayout.LayoutParams(-1, -2);
            scrollPlacement.topMargin = dp(4);
            scrollPlacement.bottomMargin = dp(4);
            drawer.addView(scroller, scrollPlacement);
            drawer.addView(ui.divider(10));

            LinearLayout actions = ui.horizontal();
            actions.setPadding(0, dp(6), 0, dp(2));

            cancelButton = ui.text("取消", 14.5f, ui.secondary);
            cancelButton.setGravity(Gravity.CENTER);
            cancelButton.setMinHeight(dp(40));
            cancelButton.setBackground(ui.ripple(12));
            cancelButton.setOnClickListener(v -> collapse());
            actions.addView(cancelButton, new LinearLayout.LayoutParams(0, -2, 1f));

            confirmButton = ui.text("保存", 14.5f, ui.accent);
            confirmButton.setTypeface(null, Typeface.BOLD);
            confirmButton.setGravity(Gravity.CENTER);
            confirmButton.setMinHeight(dp(40));
            confirmButton.setBackground(ui.ripple(12));
            confirmButton.setOnClickListener(v -> {
                if (confirmAction == null || confirmAction.test(checked)) {
                    collapse();
                }
            });
            actions.addView(confirmButton, new LinearLayout.LayoutParams(0, -2, 1f));

            drawer.addView(actions, new LinearLayout.LayoutParams(-1, -2));
            wrapper.addView(drawer);
        }

        void setCollapsedValue(CharSequence text) {
            collapsedValue = text == null ? "" : text;
            if (!open || !showingSelectAll) {
                value.setText(collapsedValue);
            }
        }

        private void syncSelectAllState() {
            if (!showingSelectAll || checked == null || itemEnabled == null) {
                return;
            }
            int enabledCount = 0;
            int selectedCount = 0;
            for (int i = 0; i < checked.length; i++) {
                if (itemEnabled[i]) {
                    enabledCount++;
                    if (checked[i]) {
                        selectedCount++;
                    }
                }
            }
            if (enabledCount == 0 || selectedCount == 0) {
                selectAllIndicator.setState(TriStateCheckView.STATE_NONE);
                value.setText("全不选");
            } else if (selectedCount == enabledCount) {
                selectAllIndicator.setState(TriStateCheckView.STATE_ALL);
                value.setText("全选");
            } else {
                selectAllIndicator.setState(TriStateCheckView.STATE_PARTIAL);
                value.setText("已选 " + selectedCount + "/" + enabledCount);
            }
        }

        void toggle(String[] items, boolean[] initialChecked, boolean[] enabledMask, String confirmText,
                Predicate<boolean[]> onConfirm) {
            toggle(items, initialChecked, enabledMask, confirmText, false, onConfirm);
        }

        void toggle(String[] items, boolean[] initialChecked, boolean[] enabledMask, String confirmText,
                boolean showSelectAll, Predicate<boolean[]> onConfirm) {
            if (open) {
                collapse();
                return;
            }
            if (activeDrawer != null && activeDrawer != this) {
                activeDrawer.collapse();
            }
            checked = new boolean[items.length];
            itemEnabled = new boolean[items.length];
            boolean anyEnabled = false;
            for (int i = 0; i < items.length; i++) {
                checked[i] = initialChecked != null && i < initialChecked.length && initialChecked[i];
                itemEnabled[i] = enabledMask == null || (i < enabledMask.length && enabledMask[i]);
                if (itemEnabled[i]) {
                    anyEnabled = true;
                }
            }
            confirmAction = onConfirm;
            confirmButton.setText(confirmText);
            cancelButton.setTextColor(ui.secondary);
            confirmButton.setTextColor(ui.accent);

            list.removeAllViews();
            scroller.scrollTo(0, 0);
            boolean scrollable = items.length > MAX_VISIBLE_ROWS;
            scroller.setVerticalScrollBarEnabled(scrollable);
            list.setPaddingRelative(0, 0, scrollable ? dp(8) : 0, 0);
            itemSwitches.clear();

            Switch[] itemToggleRefs = new Switch[items.length];
            boolean[] syncingSelection = {false};

            for (int i = 0; i < items.length; i++) {
                final int index = i;
                boolean enabled = itemEnabled[i];
                LinearLayout itemRow = paddedRow(8);
                itemRow.setMinimumHeight(dp(44));
                itemRow.setBackground(ui.ripple(12));

                TextView label = ui.text(items[i], 15, ui.primary);
                itemRow.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));

                Switch toggle = new Switch(ControlActivity.this);
                ui.styleSwitchColors(toggle);
                toggle.setChecked(checked[i]);
                toggle.setEnabled(enabled);
                toggle.setOnCheckedChangeListener((view, isChecked) -> {
                    checked[index] = isChecked;
                    if (!syncingSelection[0] && showingSelectAll) {
                        syncSelectAllState();
                    }
                });
                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(-2, -2);
                swLp.setMarginStart(dp(10));
                itemRow.addView(toggle, swLp);
                itemSwitches.add(toggle);
                itemToggleRefs[i] = toggle;

                if (!enabled) {
                    itemRow.setAlpha(0.38f);
                    itemRow.setEnabled(false);
                } else {
                    itemRow.setOnClickListener(v -> toggle.performClick());
                }
                list.addView(itemRow);
            }

            open = true;
            activeDrawer = this;
            showingSelectAll = showSelectAll && items.length > 0;
            drawer.setVisibility(View.VISIBLE);
            if (showingSelectAll) {
                collapsedValue = value.getText();
                arrow.setVisibility(View.GONE);
                selectAllIndicator.setVisibility(View.VISIBLE);
                selectAllIndicator.setEnabled(anyEnabled);
                selectAllIndicator.setAlpha(anyEnabled ? 1f : 0.38f);
                final boolean canToggleAll = anyEnabled;
                selectAllIndicator.setOnClickListener(v -> {
                    if (!open || !row.isEnabled() || !canToggleAll) {
                        return;
                    }
                    boolean target = selectAllIndicator.getState() != TriStateCheckView.STATE_ALL;
                    syncingSelection[0] = true;
                    try {
                        for (int i = 0; i < items.length; i++) {
                            if (itemEnabled[i]) {
                                checked[i] = target;
                                if (itemToggleRefs[i] != null && itemToggleRefs[i].isChecked() != target) {
                                    itemToggleRefs[i].setChecked(target);
                                }
                            }
                        }
                    } finally {
                        syncingSelection[0] = false;
                    }
                    syncSelectAllState();
                });
                syncSelectAllState();
            } else {
                selectAllIndicator.setVisibility(View.GONE);
                selectAllIndicator.setOnClickListener(null);
                arrow.setVisibility(View.VISIBLE);
                arrow.setRotation(270f);
            }
            wrapper.post(() -> {
                if (open) {
                    wrapper.requestRectangleOnScreen(
                            new Rect(0, 0, wrapper.getWidth(), wrapper.getHeight()), false);
                }
            });
        }

        void collapse() {
            if (!open) {
                return;
            }
            open = false;
            drawer.setVisibility(View.GONE);
            if (showingSelectAll) {
                showingSelectAll = false;
                selectAllIndicator.setVisibility(View.GONE);
                selectAllIndicator.setOnClickListener(null);
                arrow.setVisibility(View.VISIBLE);
                value.setText(collapsedValue);
            }
            arrow.setRotation(90f);
            if (activeDrawer == this) {
                activeDrawer = null;
            }
        }

        void restyle() {
            arrow.setImageTintList(ColorStateList.valueOf(ui.secondary));
            selectAllIndicator.setBackground(ui.ripple(10));
            selectAllIndicator.invalidate();
            cancelButton.setTextColor(ui.secondary);
            confirmButton.setTextColor(ui.accent);
            scrollThumb.setColor((ui.accent & 0x00ffffff) | 0x8c000000);
            scrollTrack.setColor(ui.dark ? 0x1fffffff : 0x14000000);
            for (Switch toggle : itemSwitches) {
                ui.styleSwitchColors(toggle);
            }
        }
    }

    private void updateCurrentThemeNote() {
        if (currentThemeNote != null) {
            String themeName = ThemePreferences.readCurrentThemeName(this);
            currentThemeNote.setText(ThemePreferences.formatCurrentThemeNote(themeName, customThemeActive));
        }
    }

    private void updateThemeLockUi(boolean animate) {
        updateCurrentThemeNote();
        if (themeLockButton != null) {
            themeLockButton.setLocked(themeLocked, animate);
        }
    }

    private void openSystemThemeManager() {
        Intent[] candidates = {
                new Intent("com.oplus.themestore.action.SET_THEME")
                        .setPackage(BuiltInThemeStore.THEME_STORE_PACKAGE),
                new Intent("com.nearme.themespace.SET_THEME")
                        .setPackage(BuiltInThemeStore.THEME_STORE_PACKAGE),
                new Intent("com.heytap.themestore.action.NEW_LOCAL_RESOURCE")
                        .setPackage(BuiltInThemeStore.THEME_STORE_PACKAGE)
        };
        RuntimeException lastError = null;
        for (Intent intent : candidates) {
            try {
                startActivity(intent);
                return;
            } catch (RuntimeException error) {
                lastError = error;
            }
        }
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(
                    BuiltInThemeStore.THEME_STORE_PACKAGE);
            if (launch != null) {
                startActivity(launch);
                return;
            }
        } catch (RuntimeException error) {
            lastError = error;
        }
        String detail = lastError != null ? lastError.getMessage() : "未找到主题商店";
        Toast.makeText(this, "无法打开主题商店「我的主题」：" + detail, Toast.LENGTH_SHORT).show();
    }

    private final class ThemeLockButton extends View {
        private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shacklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint keyholePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bodyRect = new RectF();
        private final RectF shackleRect = new RectF();
        private final Path shacklePath = new Path();
        private float lockProgress;
        private float bounceScale = 1f;
        private int lockedColor;
        private int unlockedColor;
        private ValueAnimator animator;

        ThemeLockButton(Context context) {
            super(context);
            setClickable(true);
            setFocusable(true);
            setBackground(ui.ripple(20));
            setContentDescription("锁定或解锁当前主题");
            bodyPaint.setStyle(Paint.Style.STROKE);
            bodyPaint.setStrokeCap(Paint.Cap.ROUND);
            bodyPaint.setStrokeJoin(Paint.Join.ROUND);
            shacklePaint.setStyle(Paint.Style.STROKE);
            shacklePaint.setStrokeCap(Paint.Cap.ROUND);
            shacklePaint.setStrokeJoin(Paint.Join.ROUND);
            keyholePaint.setStyle(Paint.Style.FILL);
            restyle(ui.accent, ui.secondary);
        }

        void restyle(int accentColor, int secondaryColor) {
            this.lockedColor = accentColor;
            this.unlockedColor = secondaryColor;
            invalidate();
        }

        void setLocked(boolean locked, boolean animate) {
            float target = locked ? 1f : 0f;
            if (animator != null) {
                animator.cancel();
            }
            if (!animate) {
                lockProgress = target;
                bounceScale = 1f;
                invalidate();
                return;
            }
            float start = lockProgress;
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(260L);
            animator.setInterpolator(new DecelerateInterpolator(1.6f));
            animator.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                lockProgress = start + (target - start) * t;
                bounceScale = 1f + (float) Math.sin(t * Math.PI) * 0.11f;
                invalidate();
            });
            animator.start();
        }

        private int blendColor(int c0, int c1, float t) {
            int a = Math.round(Color.alpha(c0) + (Color.alpha(c1) - Color.alpha(c0)) * t);
            int r = Math.round(Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t);
            int g = Math.round(Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t);
            int b = Math.round(Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t);
            return Color.argb(a, r, g, b);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float unit = Math.min(w, h) / 24f;
            float stroke = Math.max(2f, unit * 1.35f);
            int color = blendColor(unlockedColor, lockedColor, lockProgress);

            canvas.save();
            canvas.scale(bounceScale, bounceScale, cx, cy);

            // Padlock body
            float bw = unit * 9.6f;
            float bh = unit * 7.2f;
            float bodyTop = cy - unit * 0.2f;
            bodyRect.set(cx - bw * 0.5f, bodyTop, cx + bw * 0.5f, bodyTop + bh);
            bodyPaint.setStrokeWidth(stroke);
            bodyPaint.setColor(color);
            if (lockProgress > 0.05f) {
                Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                fillPaint.setStyle(Paint.Style.FILL);
                fillPaint.setColor(Color.argb(Math.round(lockProgress * 38f),
                        Color.red(lockedColor), Color.green(lockedColor), Color.blue(lockedColor)));
                canvas.drawRoundRect(bodyRect, unit * 2.0f, unit * 2.0f, fillPaint);
            }
            canvas.drawRoundRect(bodyRect, unit * 2.0f, unit * 2.0f, bodyPaint);

            // Keyhole dot
            keyholePaint.setColor(color);
            canvas.drawCircle(cx, bodyTop + bh * 0.52f, unit * 1.05f, keyholePaint);

            // Animated shackle: shifts straight up when unlocked (lockProgress=0)
            float shackleRadius = unit * 3.0f;
            float lift = (1f - lockProgress) * unit * 2.4f;
            float archBaseY = bodyTop - unit * 2.0f - lift;
            shacklePath.reset();
            shacklePath.moveTo(cx - shackleRadius, bodyTop + unit * 0.2f);
            shacklePath.lineTo(cx - shackleRadius, archBaseY);
            shackleRect.set(cx - shackleRadius, archBaseY - shackleRadius,
                    cx + shackleRadius, archBaseY + shackleRadius);
            shacklePath.arcTo(shackleRect, 180f, 180f, false);
            shacklePath.lineTo(cx + shackleRadius, bodyTop + unit * 0.2f - lift);
            shacklePaint.setStrokeWidth(stroke);
            shacklePaint.setColor(color);
            canvas.drawPath(shacklePath, shacklePaint);

            canvas.restore();
        }
    }

    private record SystemLockStyleItem(int id, int rank, boolean inUse, long updateTime, boolean hasThumb) {
    }

    private record SystemLockStyleCard(
            FrameLayout container, ImageView thumb, TextView inUseBadge, TextView selectedBadge) {
    }

    private LinearLayout buildSystemLockStylesPage() {
        LinearLayout root = ui.column();
        root.setClipChildren(false);

        LinearLayout content = ui.body();
        content.setPadding(dp(16), dp(4), dp(16), dp(12));
        systemLockStylesStatus = ui.text("正在读取本机系统主题锁屏样式…", 13.5f,
                ui.dark ? 0xe6ffffff : 0xd8101420);
        systemLockStylesStatus.setPadding(dp(4), dp(4), dp(4), dp(10));
        content.addView(systemLockStylesStatus);

        systemLockStylesGrid = ui.column();
        content.addView(systemLockStylesGrid, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = ui.scroll(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout actions = ui.horizontal();
        actions.setPadding(dp(16), dp(10), dp(16), dp(16));

        systemLockApplyButton = actionChip("应用", ui.accent, Color.WHITE, this::applySelectedSystemLockStyle);
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        applyLp.setMarginEnd(dp(10));
        actions.addView(systemLockApplyButton, applyLp);

        systemLockEditButton = actionChip("编辑", ui.selection, ui.accent, this::openSelectedSystemLockStyleEditor);
        actions.addView(systemLockEditButton, new LinearLayout.LayoutParams(0, dp(46), 1f));

        root.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        updateSystemLockStyleActionButtons();
        return root;
    }

    private void updateSystemLockStyleActionButtons() {
        int accentOnText = Color.luminance(ui.accent) > 0.72f ? 0xff191c2e : Color.WHITE;
        boolean hasSelection = selectedSystemLockStyleId >= 0 && systemLockStyleCards.containsKey(selectedSystemLockStyleId);
        if (systemLockApplyButton != null) {
            systemLockApplyButton.setText(applyingSystemLockStyle ? "应用中…" : "应用");
            systemLockApplyButton.setBackground(ui.shape(ui.accent, 14));
            systemLockApplyButton.setTextColor(accentOnText);
            boolean canApply = hasSelection && !applyingSystemLockStyle;
            systemLockApplyButton.setEnabled(canApply);
            systemLockApplyButton.setAlpha(canApply ? 1f : 0.45f);
        }
        if (systemLockEditButton != null) {
            systemLockEditButton.setText("编辑");
            systemLockEditButton.setBackground(ui.shape(ui.selection, 14));
            systemLockEditButton.setTextColor(ui.accent);
            boolean canEdit = hasSelection && !applyingSystemLockStyle;
            systemLockEditButton.setEnabled(canEdit);
            systemLockEditButton.setAlpha(canEdit ? 1f : 0.45f);
        }
    }

    private void updateSystemLockStyleCardsUi() {
        for (Map.Entry<Integer, SystemLockStyleCard> entry : systemLockStyleCards.entrySet()) {
            int id = entry.getKey();
            styleSystemLockStyleCard(entry.getValue(),
                    id == activeSystemLockStyleId, id == selectedSystemLockStyleId);
        }
    }

    private void applySelectedSystemLockStyle() {
        if (applyingSystemLockStyle) {
            return;
        }
        int targetId = selectedSystemLockStyleId;
        if (targetId < 0 || !systemLockStyleCards.containsKey(targetId)) {
            Toast.makeText(this, "请先选择一个系统主题", Toast.LENGTH_SHORT).show();
            return;
        }
        applyingSystemLockStyle = true;
        updateSystemLockStyleActionButtons();
        queuedStyleId = targetId;
        pumpStyleRequests();
    }

    private void openSelectedSystemLockStyleEditor() {
        if (applyingSystemLockStyle) {
            return;
        }
        int targetId = selectedSystemLockStyleId;
        if (targetId < 0 && activeSystemLockStyleId >= 0) {
            targetId = activeSystemLockStyleId;
        }
        if (targetId < 0 && !systemLockStyleItems.isEmpty()) {
            targetId = systemLockStyleItems.get(0).id();
        }
        if (targetId < 0) {
            Toast.makeText(this, "请先选择一个系统主题", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent edit = new Intent(Intent.ACTION_SET_WALLPAPER)
                    .setClassName(WallpapersApplyGuard.PACKAGE, WallpapersApplyGuard.HOME_ACTIVITY)
                    .putExtra(WallpapersApplyGuard.OPEN_LOCK_EDIT, true)
                    .putExtra(WallpapersApplyGuard.OPEN_LOCK_EDIT_ID, targetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivityForResult(edit, REQUEST_EDIT_LOCK_STYLE);
        } catch (RuntimeException unavailable) {
            Toast.makeText(this, "无法跳转系统锁屏编辑页：" + unavailable.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private interface StyleCallback {
        void complete(boolean ok, String message, Bundle extras);
    }

    private record StyleRequest(Intent intent, StyleCallback callback) {}

    private void sendStyleRequest(StyleRequest request, boolean allowWarmup) {
        currentStyleRequest = request;
        request.intent().putExtra(WallpapersApplyGuard.WARMUP, wallpaperReady);
        sendOrderedBroadcast(request.intent(), null, new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent response) {
                if (isDestroyed() || isFinishing() || currentStyleRequest != request) return;
                Bundle extras = getResultExtras(false);
                if (getResultCode() == RESULT_OK) wallpaperReady = true;
                if (extras != null && extras.getBoolean("warmup")) {
                    wallpaperReady = false;
                    if (allowWarmup && stylesResumed && screen == SYSTEM_LOCK_STYLES_PAGE) {
                        // A user-initiated foreground launch works even when background provider
                        // starts are restricted. The Wallpapers hook finishes this instance on create.
                        warmingStyles = request;
                        try {
                            startActivityForResult(new Intent(Intent.ACTION_SET_WALLPAPER)
                                    .setClassName(WallpapersApplyGuard.PACKAGE, WallpapersApplyGuard.HOME_ACTIVITY)
                                    .putExtra(WallpapersApplyGuard.WARMUP, true)
                                    .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION), REQUEST_WARM_STYLES);
                            return;
                        } catch (RuntimeException unavailable) {
                            warmingStyles = null;
                        }
                    }
                    warmupFailed = true;
                }
                finishStyleRequest(request, getResultCode() == RESULT_OK, getResultData(), extras);
            }
        }, null, RESULT_CANCELED, null, null);
    }

    private void finishStyleRequest(StyleRequest request, boolean ok, String message, Bundle extras) {
        currentStyleRequest = null;
        request.callback().complete(ok, message, extras);
        pumpStyleRequests();
    }

    private String themePickerTitle() {
        if (themePickerMode == PICKER_MODE_PAGE_WALLPAPER) {
            return "选择主题壁纸（全局）";
        }
        if (themePickerMode == PICKER_MODE_DESKTOP_WALLPAPER) {
            return "选择主题壁纸（桌面）";
        }
        return "选择使用的锁屏主题样式";
    }

    private void openThemePicker(int mode, int parentScreen) {
        selectedSystemLockStyleId = -1;
        activeSystemLockStyleId = -1;
        themePickerMode = mode;
        themePickerParent = parentScreen;
        navigate(SYSTEM_LOCK_STYLES_PAGE);
        loadSystemLockStyles();
    }

    private int activeThemeIdForMode(int defaultLockActiveId) {
        if (themePickerMode == PICKER_MODE_LOCK_STYLE) return defaultLockActiveId;
        boolean desktop = themePickerMode == PICKER_MODE_DESKTOP_WALLPAPER;
        String id = desktop ? ThemePreferences.readDesktopBgCustomId(this)
                : ThemePreferences.readPageCustomWallpaperId(this);
        int mode = desktop ? ThemePreferences.readDesktopBgMode(this) : surfaces.background();
        if (mode != SurfaceOptions.CUSTOM || CustomWallpaperStore.imageFile(this, id) == null) return -1;
        return CustomWallpaperStore.parseThemeId(id);
    }

    private void refreshWallpaperPickerState() {
        if (screen != SYSTEM_LOCK_STYLES_PAGE || themePickerMode == PICKER_MODE_LOCK_STYLE) return;
        activeSystemLockStyleId = activeThemeIdForMode(-1);
        updateSystemLockStyleCardsUi();
    }

    private void loadSystemLockStyles() {
        queuedStyleId = -1;
        applyingSystemLockStyle = false;
        warmupFailed = false;
        wallpaperReady = false;
        systemLockStylesStatus.setText("正在读取本机系统主题…");
        systemLockStylesGrid.removeAllViews();
        if (systemLockStylesGrid.getParent() instanceof View content
                && content.getParent() instanceof ScrollView scroll) scroll.scrollTo(0, 0);
        systemLockStyleItems.clear();
        systemLockStyleCards.clear();
        nextStyleThumb = 0;
        updateSystemLockStyleActionButtons();
        Intent query = controlIntent()
                .putExtra(SYSTEM_LOCK_STYLE_ACTION, WallpapersApplyGuard.METHOD_LIST_THEMES);
        sendStyleRequest(new StyleRequest(query, (ok, message, extras) -> {
            if (!ok || extras == null) {
                systemLockStylesStatus.setText(message != null && !message.isEmpty()
                        ? message : "无法读取系统主题，请检查系统界面与壁纸作用域");
                updateSystemLockStyleActionButtons();
                return;
            }
            activeSystemLockStyleId = activeThemeIdForMode(extras.getInt("active_id", -1));
            try {
                JSONArray arr = new JSONArray(extras.getString("themes_json", "[]"));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    systemLockStyleItems.add(new SystemLockStyleItem(
                            o.getInt("id"), o.optInt("rank"), o.optBoolean("inUse"),
                            o.optLong("updateTime"), o.optBoolean("hasThumb")));
                }
            } catch (JSONException invalid) {
                systemLockStyleItems.clear();
                systemLockStylesStatus.setText("系统主题列表格式异常");
                updateSystemLockStyleActionButtons();
                return;
            }
            boolean keepSelected = false;
            boolean hasActive = false;
            for (SystemLockStyleItem item : systemLockStyleItems) {
                if (item.id() == selectedSystemLockStyleId) {
                    keepSelected = true;
                }
                if (item.id() == activeSystemLockStyleId) {
                    hasActive = true;
                }
            }
            if (!keepSelected) {
                if (hasActive) {
                    selectedSystemLockStyleId = activeSystemLockStyleId;
                } else {
                    selectedSystemLockStyleId = systemLockStyleItems.isEmpty()
                            ? -1 : systemLockStyleItems.get(0).id();
                }
            }
            renderSystemLockStylesGrid();
        }), true);
    }

    // Only one ordered result in flight. A tap takes priority over remaining thumbnails.
    private void pumpStyleRequests() {
        if (!stylesResumed || screen != SYSTEM_LOCK_STYLES_PAGE || currentStyleRequest != null) return;
        if (queuedStyleId >= 0) {
            int id = queuedStyleId;
            queuedStyleId = -1;
            if (themePickerMode == PICKER_MODE_LOCK_STYLE) {
                applySystemLockStyle(id);
            } else {
                applyThemeDesktopWallpaper(id);
            }
            return;
        }
        if (warmupFailed) return;
        while (nextStyleThumb < systemLockStyleItems.size()) {
            SystemLockStyleItem item = systemLockStyleItems.get(nextStyleThumb++);
            if (item.hasThumb()) {
                loadSystemLockStyleThumb(item.id(), true);
                return;
            }
        }
    }

    private void renderSystemLockStylesGrid() {
        if (systemLockStylesGrid == null) {
            return;
        }
        systemLockStylesGrid.removeAllViews();
        systemLockStyleCards.clear();
        if (systemLockStyleItems.isEmpty()) {
            selectedSystemLockStyleId = -1;
            if (systemLockStylesStatus != null) {
                systemLockStylesStatus.setText(themePickerMode == PICKER_MODE_LOCK_STYLE
                        ? "本机暂无已保存的系统主题锁屏样式" : "本机暂无已保存的系统主题壁纸");
                systemLockStylesStatus.setVisibility(View.VISIBLE);
            }
            updateSystemLockStyleActionButtons();
            return;
        }
        if (systemLockStylesStatus != null) {
            String hint = switch (themePickerMode) {
                case PICKER_MODE_PAGE_WALLPAPER -> "点击缩略图选中系统主题，点击底部「应用」提取主题桌面壁纸到全局页面背景";
                case PICKER_MODE_DESKTOP_WALLPAPER -> "点击缩略图选中系统主题，点击底部「应用」提取主题桌面壁纸到桌面背景";
                default -> "点击缩略图选中样式，点击底部「应用」或「编辑」（不影响桌面与当前主题）";
            };
            systemLockStylesStatus.setText(hint);
            systemLockStylesStatus.setVisibility(View.VISIBLE);
        }

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int gap = dp(10);
        int cellW = Math.max(dp(84), (screenW - dp(32) - gap * 2) / 3);
        int cellH = Math.round(cellW * 2.02f);

        for (int i = 0; i < systemLockStyleItems.size(); i += 3) {
            LinearLayout row = ui.horizontal();
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = gap;
            for (int col = 0; col < 3; col++) {
                int idx = i + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, cellH, 1f);
                if (col > 0) {
                    cellLp.setMarginStart(gap);
                }
                if (idx >= systemLockStyleItems.size()) {
                    View spacer = new View(this);
                    row.addView(spacer, cellLp);
                    continue;
                }
                SystemLockStyleItem item = systemLockStyleItems.get(idx);
                FrameLayout card = new FrameLayout(this);
                card.setClipToOutline(true);
                card.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
                    }
                });
                card.setElevation(dp(3));

                ImageView thumbView = new ImageView(this);
                thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbView.setBackgroundColor(ui.dark ? 0xff282b3b : 0xffe4e7f0);
                card.addView(thumbView, new FrameLayout.LayoutParams(-1, -1));

                TextView badge = ui.text("使用中", 10.5f, Color.WHITE);
                badge.setTypeface(null, Typeface.BOLD);
                badge.setPadding(dp(7), dp(2), dp(7), dp(2));
                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setColor(0xb8101420);
                badgeBg.setCornerRadius(dp(9));
                badgeBg.setStroke(Math.max(1, Math.round(ui.dpF(0.75f))), 0x55ffffff);
                badge.setBackground(badgeBg);
                FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
                badgeLp.setMarginEnd(dp(6));
                badgeLp.bottomMargin = dp(6);
                card.addView(badge, badgeLp);

                TextView selectedBadge = ui.text("已选", 10f, Color.WHITE);
                selectedBadge.setTypeface(null, Typeface.BOLD);
                selectedBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
                FrameLayout.LayoutParams selLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                selLp.setMarginStart(dp(6));
                selLp.topMargin = dp(6);
                card.addView(selectedBadge, selLp);

                SystemLockStyleCard holder = new SystemLockStyleCard(card, thumbView, badge, selectedBadge);
                systemLockStyleCards.put(item.id(), holder);
                styleSystemLockStyleCard(holder,
                        item.id() == activeSystemLockStyleId, item.id() == selectedSystemLockStyleId);

                card.setOnClickListener(v -> {
                    if (!applyingSystemLockStyle && selectedSystemLockStyleId != item.id()) {
                        selectedSystemLockStyleId = item.id();
                        updateSystemLockStyleCardsUi();
                        updateSystemLockStyleActionButtons();
                    }
                });
                row.addView(card, cellLp);
            }
            systemLockStylesGrid.addView(row, rowLp);
        }
        updateSystemLockStyleActionButtons();
    }

    private void styleSystemLockStyleCard(SystemLockStyleCard card, boolean active, boolean selected) {
        card.inUseBadge().setVisibility(active ? View.VISIBLE : View.GONE);
        int accentOnText = Color.luminance(ui.accent) > 0.72f ? 0xff191c2e : Color.WHITE;
        TextView selBadge = card.selectedBadge();
        selBadge.setVisibility(selected ? View.VISIBLE : View.GONE);
        if (selected) {
            GradientDrawable selBg = new GradientDrawable();
            selBg.setColor(ui.accent);
            selBg.setCornerRadius(dp(9));
            selBadge.setBackground(selBg);
            selBadge.setTextColor(accentOnText);
        }
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(Color.TRANSPARENT);
        fg.setCornerRadius(dp(14));
        if (selected) {
            fg.setStroke(Math.max(dp(2), Math.round(ui.dpF(2.5f))), ui.accent);
            card.container().setElevation(dp(6));
        } else if (active) {
            fg.setStroke(dp(1), ui.dark ? 0x88ffffff : 0x55101420);
            card.container().setElevation(dp(3));
        } else {
            fg.setStroke(Math.max(1, Math.round(ui.dpF(0.75f))), ui.dark ? 0x26ffffff : 0x18000000);
            card.container().setElevation(dp(2));
        }
        card.container().setForeground(fg);
    }

    private void loadSystemLockStyleThumb(int themeId, boolean retry) {
        Intent req = controlIntent()
                .putExtra(SYSTEM_LOCK_STYLE_ACTION, WallpapersApplyGuard.METHOD_GET_THUMB)
                .putExtra(SYSTEM_LOCK_STYLE_ARG, themePickerMode == PICKER_MODE_LOCK_STYLE
                        ? String.valueOf(themeId) : "desktop:" + themeId);
        sendStyleRequest(new StyleRequest(req, (ok, message, extras) -> {
            byte[] bytes = ok && extras != null ? extras.getByteArray("thumb_bytes") : null;
            Bitmap bmp = bytes == null ? null : BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp == null) {
                if (retry && !warmupFailed && stylesResumed && screen == SYSTEM_LOCK_STYLES_PAGE) {
                    loadSystemLockStyleThumb(themeId, false);
                } else if (warmupFailed) {
                    systemLockStylesStatus.setText(message);
                }
                return;
            }
            SystemLockStyleCard card = systemLockStyleCards.get(themeId);
            if (card != null) card.thumb().setImageBitmap(bmp);
        }), true);
    }

    private void applySystemLockStyle(int themeId) {
        Intent req = controlIntent()
                .putExtra(SYSTEM_LOCK_STYLE_ACTION, WallpapersApplyGuard.METHOD_APPLY_LOCK_STYLE)
                .putExtra(SYSTEM_LOCK_STYLE_ARG, String.valueOf(themeId));
        sendStyleRequest(new StyleRequest(req, (ok, message, extras) -> {
            applyingSystemLockStyle = false;
            if (ok) {
                warmupFailed = false;
                activeSystemLockStyleId = themeId;
                selectedSystemLockStyleId = themeId;
                updateSystemLockStyleCardsUi();
            }
            updateSystemLockStyleActionButtons();
            Toast.makeText(this, message != null ? message : "系统界面未响应", Toast.LENGTH_SHORT).show();
        }), true);
    }

    private void applyThemeDesktopWallpaper(int themeId) {
        final int targetMode = themePickerMode;
        Intent req = controlIntent()
                .putExtra(SYSTEM_LOCK_STYLE_ACTION, WallpapersApplyGuard.METHOD_GET_DESKTOP_WALLPAPER)
                .putExtra(SYSTEM_LOCK_STYLE_ARG, String.valueOf(themeId));
        sendStyleRequest(new StyleRequest(req, (ok, message, extras) -> {
            if (!ok || extras == null || extras.getInt("theme_id", -1) != themeId) {
                applyingSystemLockStyle = false;
                updateSystemLockStyleActionButtons();
                Toast.makeText(this, !ok && message != null ? message : "主题壁纸返回数据无效", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean desktop = targetMode == PICKER_MODE_DESKTOP_WALLPAPER;
            String slot = desktop ? "desktop" : "page";
            String previousId = desktop ? ThemePreferences.readDesktopBgCustomId(this)
                    : ThemePreferences.readPageCustomWallpaperId(this);
            String savedId = CustomWallpaperStore.saveThemeWallpaper(this, slot, themeId,
                    extras.getByteArray("desktop_wallpaper_jpeg"));
            if (savedId == null) {
                applyingSystemLockStyle = false;
                updateSystemLockStyleActionButtons();
                Toast.makeText(this, "保存主题壁纸缓存失败", Toast.LENGTH_SHORT).show();
                return;
            }
            // Serialize the commit with extraction, independently of the onResume status probe.
            Intent commit = controlIntent().putExtra(desktop ? DESKTOP_BG_CUSTOM_ID : PAGE_CUSTOM_WALLPAPER_ID, savedId);
            if (desktop) {
                commit.putExtra(DESKTOP_BG_MODE, SurfaceOptions.CUSTOM);
            } else if (!hasEffectivePageBgMode(SurfaceOptions.CUSTOM)) {
                commit.putExtra(SURFACE_OPTIONS, surfaces.withMode(false, -1, SurfaceOptions.CUSTOM).encode());
            }
            sendStyleRequest(new StyleRequest(commit, (accepted, status, ignored) -> {
                applyingSystemLockStyle = false;
                String currentId = desktop ? ThemePreferences.readDesktopBgCustomId(this)
                        : ThemePreferences.readPageCustomWallpaperId(this);
                boolean saved = accepted && savedId.equals(currentId);
                if (saved) {
                    warmupFailed = false;
                    CustomWallpaperStore.discardSuperseded(this, slot, previousId);
                } else if (!currentId.isEmpty() && currentId.equals(previousId)) {
                    CustomWallpaperStore.discardSuperseded(this, slot, savedId);
                }
                surfaces = SurfaceOptions.read(this, appearance);
                updateAppearance();
                refreshWallpaperPickerState();
                updateSystemLockStyleActionButtons();
                boolean modeActive = desktop
                        ? ThemePreferences.readDesktopBgMode(this) == SurfaceOptions.CUSTOM
                        : hasEffectivePageBgMode(SurfaceOptions.CUSTOM);
                String feedback = !saved ? "主题壁纸设置未保存，请检查系统界面响应"
                        : !modeActive ? "已保存壁纸，当前未使用自定义背景"
                        : desktop ? "已应用桌面背景" : "已应用全局页面背景";
                Toast.makeText(this, feedback, Toast.LENGTH_SHORT).show();
            }), false);
        }), true);
    }

    private static final class WallpaperBackdropView extends View {
        private final Paint bitmapPaint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final Rect srcRect = new Rect();
        private final Rect dstRect = new Rect();
        private Bitmap bitmap;

        WallpaperBackdropView(Context context) {
            super(context);
        }

        void setImageBitmap(Bitmap bmp) {
            if (bitmap != bmp) {
                bitmap = bmp;
                invalidate();
            }
        }

        void setColorFilter(ColorFilter filter) {
            bitmapPaint.setColorFilter(filter);
            invalidate();
        }

        void clearColorFilter() {
            if (bitmapPaint.getColorFilter() != null) {
                bitmapPaint.setColorFilter(null);
                invalidate();
            }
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
            if (bw == vw && bh == vh) {
                srcRect.set(0, 0, bw, bh);
            } else {
                float scale = Math.max((float) vw / bw, (float) vh / bh);
                int cropW = Math.max(1, Math.min(bw, Math.round(vw / scale)));
                int cropH = Math.max(1, Math.min(bh, Math.round(vh / scale)));
                int left = Math.max(0, (bw - cropW) / 2);
                int top = Math.max(0, (bh - cropH) / 2);
                srcRect.set(left, top, left + cropW, top + cropH);
            }
            dstRect.set(0, 0, vw, vh);
            canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint);
        }
    }

    private final class LiquidGlassDockLayout extends LinearLayout {
        private final Rect dockBounds = new Rect();
        private final RectF dockRectF = new RectF();
        private final Path dockPath = new Path();
        private final float[] dockCorners = new float[4];
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] dockLoc = new int[2];
        private final int[] rootLoc = new int[2];

        LiquidGlassDockLayout() {
            super(ControlActivity.this);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setWillNotDraw(false);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                super.onDraw(canvas);
                return;
            }
            dockBounds.set(0, 0, w, h);
            dockRectF.set(0f, 0f, w, h);
            float radius = h * 0.5f;
            dockPath.rewind();
            dockPath.addRoundRect(dockRectF, radius, radius, Path.Direction.CW);
            LiquidGlass.setUniformRadius(dockCorners, radius);

            boolean refracted = false;
            if (!drawingDockBackdrop && pages != null && pages.isLaidOut() && rootContainer != null) {
                getLocationInWindow(dockLoc);
                MaterialParams.setActive(materialParams != null ? materialParams : MaterialParams.STANDARD);
                drawingDockBackdrop = true;
                try {
                    refracted = LiquidGlass.drawRefractedBackdrop(canvas, this, dockBounds,
                            dockCorners, dockPath, 8f, 18f, 22f, 0.36f, 255,
                            (recording, padded) -> {
                                Drawable background = rootContainer.getBackground();
                                recording.drawColor(background instanceof ColorDrawable color
                                        ? color.getColor() : ui.background);
                                drawLayer(recording, uiWallpaperLayer);
                                drawLayer(recording, uiScrimLayer);
                                drawLayer(recording, pages);
                                return true;
                            });
                } finally {
                    drawingDockBackdrop = false;
                }
            }

            if (!refracted) {
                int baseGlass = ui.dark ? 0xd2222536 : 0xe4ffffff;
                fillPaint.setStyle(Paint.Style.FILL);
                fillPaint.setColor(baseGlass);
                canvas.drawPath(dockPath, fillPaint);
            }

            int tint = ui.dark ? 0x48141826 : 0x38ffffff;
            LiquidGlass.drawSpecularOverlay(canvas, this, dockBounds, dockCorners, dockPath,
                    true, !refracted, 255, tint);

            super.onDraw(canvas);
        }

        private void drawLayer(Canvas canvas, View layer) {
            if (layer == null || layer.getVisibility() != View.VISIBLE) return;
            layer.getLocationInWindow(rootLoc);
            int save = canvas.save();
            try {
                canvas.translate(rootLoc[0] - dockLoc[0], rootLoc[1] - dockLoc[1]);
                layer.draw(canvas);
            } finally {
                canvas.restoreToCount(save);
            }
        }
    }

    private static boolean isFeatureScreen(int destination) {
        return destination == 1 || (destination >= 3 && destination != RUNTIME_LOGS_PAGE
                && destination != DEVICE_INFO_PAGE && destination != ABOUT_PAGE);
    }

    private void initThemePresetState() {
        if (preferences.contains(PREF_THEME_PRESET)) {
            activeThemePreset = ThemePreset.clampStoredPreset(
                    preferences.getInt(PREF_THEME_PRESET, ThemePreset.NONE));
        } else {
            activeThemePreset = detectCurrentThemePreset();
            saveThemePresetMode(activeThemePreset);
        }
        int storedBase = ThemePreset.clampStoredPreset(
                preferences.getInt(PREF_THEME_PRESET_BASE, ThemePreset.NONE));
        if (ThemePreset.isPresetMode(activeThemePreset)) {
            baseThemePreset = activeThemePreset;
            if (storedBase != baseThemePreset) {
                saveThemePresetBase(baseThemePreset);
            }
        } else if (activeThemePreset == ThemePreset.CUSTOM && ThemePreset.isPresetMode(storedBase)) {
            baseThemePreset = storedBase;
        } else {
            baseThemePreset = ThemePreset.NONE;
        }
        if (preferences.contains(PREF_CUSTOM_MENU_ENABLED)) {
            customMenuEnabled = preferences.getBoolean(PREF_CUSTOM_MENU_ENABLED, false);
        } else {
            customMenuEnabled = activeThemePreset == ThemePreset.CUSTOM;
            saveCustomMenuEnabled(customMenuEnabled);
        }
        syncThemePresetUi(false);
    }

    private void saveThemePresetMode(int preset) {
        preferences.edit().putInt(PREF_THEME_PRESET, ThemePreset.clampStoredPreset(preset)).apply();
    }

    private void saveThemePresetBase(int preset) {
        preferences.edit().putInt(PREF_THEME_PRESET_BASE,
                ThemePreset.isPresetMode(preset) ? preset : ThemePreset.NONE).apply();
    }

    private void saveCustomMenuEnabled(boolean enabled) {
        preferences.edit().putBoolean(PREF_CUSTOM_MENU_ENABLED, enabled).apply();
    }

    private static String themePresetNoteText(int preset) {
        if (ThemePreset.isPresetMode(preset)) {
            return ThemePreset.noteFor(preset);
        }
        if (preset == ThemePreset.CUSTOM) {
            return "已自定义修改，点选胶囊重选";
        }
        return "未启用预设，点选胶囊快速应用";
    }

    private int detectCurrentThemePreset() {
        RenderOptions render = appearance != null ? appearance : RenderOptions.read(this);
        SurfaceOptions surface = surfaces != null ? surfaces : SurfaceOptions.read(this, render);
        int follow = ThemePreferences.readLockFollow(this);
        boolean qs = !Boolean.FALSE.equals(ThemePreferences.readNotificationOption(this, QS_THEME));
        boolean ongoing = Boolean.TRUE.equals(ThemePreferences.readNotificationOption(this, ONGOING_SNOWFLAKES));
        boolean darkSolid = Boolean.TRUE.equals(ThemePreferences.readNotificationOption(this, NOTIFICATION_DARK_SOLID));
        boolean dark = Boolean.TRUE.equals(ThemePreferences.read(this));
        int lockChargingStyle = ThemePreferences.readChibiCharge(this)
                ? ThemePreset.LOCK_CHARGING_CHIBI
                : (follow & ThemePreferences.FOLLOW_CHARGING) != 0
                        ? ThemePreset.LOCK_CHARGING_FOLLOW
                        : ThemePreset.LOCK_CHARGING_DEFAULT;
        ThemePreset.Spec current = new ThemePreset.Spec(
                ThemePreferences.readModule(this).style(),
                ThemePreferences.readBannerSync(this),
                ThemePreferences.readVolumeStyle(this),
                ThemePreferences.readPowerSliderStyle(this),
                qs, ongoing, darkSolid,
                ThemePreferences.readTileBlurStyle(this),
                ThemePreferences.readTileLiquidGlass(this),
                ThemePreferences.readSliderLiquidEffect(this),
                ThemePreferences.readFluidCloudStyle(this),
                ThemePreferences.readLockIslandStyle(this),
                dark,
                render.colorEnabled(),
                render.effectiveMode(-1, (follow & ThemePreferences.FOLLOW_COLOR) != 0),
                surface.cards(),
                surface.background(),
                ThemePreferences.readIconStyle(this),
                ThemePreferences.readLockCardShift(this),
                ThemePreferences.readLockHighRefreshRate(this),
                ThemePreferences.readLockPageBgSync(this),
                ThemePreferences.readLockCyclicSwipe(this),
                ThemePreferences.readLockBlankTapPages(this),
                ThemePreferences.readChibiWallpaperFollow(this),
                ThemePreferences.readCardClockThemeGradient(this),
                ThemePreferences.readBrowserHideSearchCard(this),
                ThemePreferences.readOtaCard(this),
                lockChargingStyle,
                ThemePreferences.readWallpaperEffect(this),
                ThemePreferences.readDesktopBgMode(this));
        boolean hasScopeSurfaceOverride = false;
        for (SurfaceOptions.Choice choice : surface.scopes()) {
            if (choice.cards() != SurfaceOptions.INHERIT || choice.background() != SurfaceOptions.INHERIT) {
                hasScopeSurfaceOverride = true;
                break;
            }
        }
        boolean hasScopeColorOverride = false;
        for (RenderOptions.Override override : render.overrides()) {
            if (override.colorMode() != RenderOptions.INHERIT
                    || override.landscape() != RenderOptions.INHERIT
                    || override.color() != RenderOptions.DEFAULT_COLOR) {
                hasScopeColorOverride = true;
                break;
            }
        }
        boolean supportsZipIcon = GlobalIconStyle.currentIconPackProfile(this).supportsZipStyle();
        int detected = ThemePreset.detectInitialPreset(
                current, hasScopeSurfaceOverride, hasScopeColorOverride, supportsZipIcon);
        boolean hasExtraOverride = hasNonPresetFeatureOverrides(render, surface, follow,
                ThemePreset.extrasFor(detected));
        if (hasExtraOverride) {
            return ThemePreset.CUSTOM;
        }
        return detected;
    }

    private boolean hasNonPresetFeatureOverrides(RenderOptions render, SurfaceOptions surface, int follow,
            ThemePreset.Extras extras) {
        if (ThemePreferences.readQsCornerRadius(this) != ThemePreferences.QS_CORNER_DEFAULT
                || ThemePreferences.readLargeTileGlow(this) != extras.largeTileGlow()
                || ThemePreferences.readCharacterArt(this) != extras.characterArt()
                || ThemePreferences.readAutoBrightnessDim(this) != extras.autoBrightnessDim()
                || ThemePreferences.readMuteVolumeDim(this) != extras.muteVolumeDim()
                || ThemePreferences.readLockShortcuts(this)
                || !ThemePreferences.readLockThemeCharging(this)
                || ThemePreferences.readLockCustomPage(this)
                || ThemePreferences.readLockPanoramicAod(this)
                || !ThemePreferences.readLockEntryAnimation(this)
                || ThemePreferences.readLockWidgetStyleFollow(this) != extras.lockWidgetStyleFollow()
                || !ThemePreferences.DEFAULT_LOCK_PAGE_ORDER.equals(ThemePreferences.readLockPageOrder(this))
                || (follow & ~ThemePreferences.FOLLOW_CHARGING) != 0
                || LockWallpaper.options(this) != 0
                || !ThemePreferences.readPhoneArt(this)
                || !ThemePreferences.readChibiWallpaperEnabled(this)
                || !ThemePreferences.readGlobalAdaptation(this)
                || !ThemePreferences.readFingerprintTheme(this)
                || !ThemePreferences.readFingerprintThemeStyle(this)
                || ThemePreferences.readFingerprintAccentFollow(this) != extras.fingerprintAccentFollow()
                || ThemePreferences.readThirdPartyIconRadius(this) != ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT
                || Float.compare(ThemePreferences.readThirdPartyIconCrop(this),
                        ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT) != 0
                || Float.compare(ThemePreferences.readThirdPartyIconScale(this),
                        ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT) != 0
                || ThemePreferences.readThirdPartyIconRemoveBg(this)
                || !ThemePreferences.iconRules(this).isEmpty()
                || ThemePreferences.readThirdPartyIconTint(this) != ThemePreferences.THIRD_PARTY_ICON_TINT_OFF
                || ThemePreferences.readThirdPartyIconGlossStrength(this)
                        != ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT
                || ThemePreferences.readThirdPartyIconGradientStrength(this)
                        != ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT
                || ThemePreferences.readThirdPartyIconGradientHue(this)
                        != ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT
                || !ThemePreferences.readWallpaperEffectEnabled(this)
                || ThemePreferences.readPagePresetWallpaper(this) != 0
                || !ThemePreferences.readPageCustomWallpaperId(this).isEmpty()
                || ThemePreferences.readDesktopBgPreset(this) != 0
                || !ThemePreferences.readDesktopBgCustomId(this).isEmpty()
                || render.perScope()
                || render.immersive()
                || render.color() != RenderOptions.DEFAULT_COLOR
                || !presetBackgroundParams(extras).equals(surface.params())
                || !MaterialParams.STANDARD.equals(MaterialParams.read(this))) {
            return true;
        }
        if (!standaloneArtwork) {
            SharedPreferences art = LockArtworkProvider.preferences(this);
            int artFlags = LockArtworkProvider.flags(art);
            boolean signature = (artFlags & LockArtworkProvider.SIGNATURE) != 0;
            boolean showLogo = (artFlags & LockArtworkProvider.SHOW_LOGO) != 0;
            boolean showPhone = (artFlags & LockArtworkProvider.SHOW_PHONE) != 0;
            boolean customArtFlags = (artFlags
                    & (LockArtworkProvider.CUSTOM_PHONE | LockArtworkProvider.FLAT_PHONE_ART)) != 0;
            String activeLogo = LockArtworkProvider.activeLogo(art);
            if (signature || !showLogo || !showPhone || customArtFlags
                    || (activeLogo != null && !activeLogo.isEmpty())) {
                return true;
            }
        }
        return false;
    }

    private void commitLocalPresetDefaults(int preset) {
        ThemePreset.Spec spec = ThemePreset.specFor(preset, ThemePreset.BG_DEFAULT);
        preferences.edit()
                .putBoolean(QS_THEME, spec.qsTheme())
                .putBoolean(ONGOING_SNOWFLAKES, spec.ongoingSnowflakes())
                .putBoolean(NOTIFICATION_DARK_SOLID, spec.notificationDarkSolid())
                .putBoolean(DARK_THEME, spec.darkTheme())
                .apply();
        if (!standaloneArtwork) {
            SharedPreferences art = LockArtworkProvider.preferences(this);
            int flags = LockArtworkProvider.flags(art);
            int nextFlags = flags;
            nextFlags &= ~LockArtworkProvider.SIGNATURE;
            nextFlags |= LockArtworkProvider.SHOW_LOGO | LockArtworkProvider.SHOW_PHONE;
            nextFlags &= ~(LockArtworkProvider.CUSTOM_PHONE | LockArtworkProvider.FLAT_PHONE_ART);
            String currentLogo = LockArtworkProvider.activeLogo(art);
            boolean logoChanged = currentLogo != null && !currentLogo.isEmpty();
            if (nextFlags != flags || logoChanged) {
                SharedPreferences.Editor editor = art.edit();
                if (nextFlags != flags) {
                    editor.putInt(LockArtworkProvider.DISPLAY_FLAGS, nextFlags);
                }
                if (logoChanged) {
                    editor.putString(LockArtworkProvider.ACTIVE_LOGO, "");
                }
                LockArtworkProvider.save(this, editor);
            }
        }
        if (lockSignature != null) {
            boolean prevSyncing = syncing;
            syncing = true;
            try {
                lockSignature.setChecked(false);
            } finally {
                syncing = prevSyncing;
            }
        }
    }

    private void syncThemePresetUi(boolean animatePill) {
        if (themePresetPill != null) {
            themePresetPill.setPresetState(activeThemePreset, baseThemePreset, animatePill);
        }
        if (themePresetPreview != null) {
            themePresetPreview.setVisibility(View.VISIBLE);
            themePresetPreview.setPreviewPreset(activeThemePreset);
            themePresetPreview.invalidate();
        }
        if (themePresetCustomSwitch != null) {
            boolean prevSyncing = syncing;
            syncing = true;
            try {
                themePresetCustomSwitch.setChecked(customMenuEnabled);
            } finally {
                syncing = prevSyncing;
            }
        }
        updateThemePresetBadge(activeThemePreset);
        if (themePresetNote != null) {
            themePresetNote.setText(themePresetNoteText(activeThemePreset));
        }
        boolean showFeatures = customMenuEnabled;
        updateFeaturesTabVisibility(showFeatures, animatePill);
        refreshTabVisuals();
        if (!showFeatures && isFeatureScreen(screen)) {
            navigate(0);
        }
    }

    private void updateFeaturesTabVisibility(boolean show, boolean animate) {
        if (tabs.size() <= 1 || navigation == null) {
            return;
        }
        View tab = tabs.get(1).container;
        if (!(tab.getLayoutParams() instanceof LinearLayout.LayoutParams lp)) {
            tab.setVisibility(show ? View.VISIBLE : View.GONE);
            tab.setClickable(show);
            invalidateDock();
            return;
        }
        float target = show ? 1f : 0f;
        if (!animate || !navigation.isLaidOut()) {
            if (featuresTabAnimator != null) {
                featuresTabAnimator.cancel();
                featuresTabAnimator = null;
            }
            featuresTabFraction = target;
            applyFeaturesTabFraction(tab, lp, target);
            tab.setVisibility(show ? View.VISIBLE : View.GONE);
            tab.setClickable(show);
            invalidateDock();
            return;
        }
        if (featuresTabAnimator == null
                && Math.abs(featuresTabFraction - target) < 0.001f
                && tab.getVisibility() == (show ? View.VISIBLE : View.GONE)) {
            tab.setClickable(show);
            return;
        }
        if (featuresTabAnimator != null) {
            featuresTabAnimator.cancel();
            featuresTabAnimator = null;
        }
        final float start = featuresTabFraction;
        tab.setVisibility(View.VISIBLE);
        tab.setClickable(show);
        final ValueAnimator animator = ValueAnimator.ofFloat(start, target);
        animator.setDuration(280L);
        animator.setInterpolator(new android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f));
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            featuresTabFraction = t;
            applyFeaturesTabFraction(tab, lp, t);
            invalidateDock();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (featuresTabAnimator == animation) {
                    featuresTabAnimator = null;
                }
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!show && featuresTabFraction <= 0.001f) {
                    tab.setVisibility(View.GONE);
                }
                invalidateDock();
            }
        });
        featuresTabAnimator = animator;
        animator.start();
    }

    private void applyFeaturesTabFraction(View tab, LinearLayout.LayoutParams lp, float t) {
        lp.weight = t;
        int margin = Math.round(dp(3) * t);
        lp.setMarginStart(margin);
        lp.setMarginEnd(margin);
        float contentAlpha = Math.max(0f, Math.min(1f, (t - 0.18f) / 0.82f));
        tab.setAlpha(contentAlpha);
        float scale = 0.76f + 0.24f * t;
        tab.setScaleX(scale);
        tab.setScaleY(scale);
        tab.setTranslationY(dp(5) * (1f - t));
        tab.setLayoutParams(lp);
    }

    private void onThemePresetPreviewHover(int previewPreset) {
        if (themePresetPreview != null) {
            themePresetPreview.setPreviewPreset(previewPreset);
        }
        if (themePresetNote != null) {
            themePresetNote.setText(themePresetNoteText(previewPreset));
        }
        updateThemePresetBadge(previewPreset);
    }

    private void updateThemePresetBadge(int preset) {
        if (themePresetBadge == null) {
            return;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(ui.dpF(14));
        if (ThemePreset.isPresetMode(preset)) {
            bg.setColor(SettingsUi.blend(ui.surface, ui.accent, ui.dark ? 0.30f : 0.14f));
            int strokeColor = (ui.accent & 0x00ffffff) | (ui.dark ? 0x66000000 : 0x45000000);
            bg.setStroke(Math.max(1, Math.round(ui.dpF(1f))), strokeColor);
            themePresetBadge.setTextColor(ui.accent);
            themePresetBadge.setText(ThemePreset.label(preset));
        } else if (preset == ThemePreset.CUSTOM) {
            bg.setColor(SettingsUi.blend(ui.surface, ui.accent, ui.dark ? 0.24f : 0.12f));
            int strokeColor = (ui.accent & 0x00ffffff) | (ui.dark ? 0x58000000 : 0x3c000000);
            bg.setStroke(Math.max(1, Math.round(ui.dpF(1f))), strokeColor);
            themePresetBadge.setTextColor(ui.accent);
            themePresetBadge.setText("自定义");
        } else {
            bg.setColor(ui.dark ? 0x22ffffff : 0x10000000);
            bg.setStroke(Math.max(1, Math.round(ui.dpF(1f))), ui.dark ? 0x2effffff : 0x1c000000);
            themePresetBadge.setTextColor(ui.secondary);
            themePresetBadge.setText("未启用");
        }
        themePresetBadge.setBackground(bg);
        themePresetBadge.setVisibility(View.VISIBLE);
    }

    private void onCustomPresetSwitchChanged(boolean enabled) {
        if (waiting) {
            syncThemePresetUi(false);
            return;
        }
        customMenuEnabled = enabled;
        saveCustomMenuEnabled(enabled);
        syncThemePresetUi(true);
    }

    private void markThemePresetCustomized() {
        if (ThemePreset.isPresetMode(activeThemePreset)) {
            baseThemePreset = activeThemePreset;
            saveThemePresetBase(baseThemePreset);
        }
        boolean changed = activeThemePreset != ThemePreset.CUSTOM;
        activeThemePreset = ThemePreset.CUSTOM;
        if (changed) {
            saveThemePresetMode(ThemePreset.CUSTOM);
        }
        syncThemePresetUi(changed);
    }

    private void reconcileThemePresetAfterControl(Intent intent, boolean ok) {
        if (!ok || intent == null) {
            return;
        }
        if (RESTART.equals(intent.getAction()) || RESTART_PHONE.equals(intent.getAction())) {
            return;
        }
        if (!isPresetAffectingControlIntent(intent)) {
            return;
        }
        markThemePresetCustomized();
    }

    private static boolean isPresetAffectingControlIntent(Intent intent) {
        Bundle extras = intent.getExtras();
        if (extras == null || extras.isEmpty()) {
            return false;
        }
        for (String key : extras.keySet()) {
            if (!SHORTCUT_QUERY.equals(key)
                    && !MODULE_ENABLED.equals(key)
                    && !LOCK_SYSTEM_APPLY_GUARD.equals(key)
                    && !DISABLE_FLAG_SECURE.equals(key)
                    && !DISABLE_SCREEN_RECORD_PROTECT.equals(key)
                    && !MODULE_SCOPES.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private void onThemePresetSelected(int targetPreset) {
        if (!customThemeActive || moduleEnabled == null || !moduleEnabled.isChecked() || waiting) {
            if (themePresetPill != null) {
                themePresetPill.setPresetState(activeThemePreset, baseThemePreset, true);
            }
            onThemePresetPreviewHover(activeThemePreset);
            return;
        }
        if (!ThemePreset.isPresetMode(targetPreset)) {
            onThemePresetPreviewHover(activeThemePreset);
            return;
        }
        if (themePresetPill != null) {
            themePresetPill.setPresetState(targetPreset, targetPreset, true);
        }
        if (themePresetPreview != null) {
            themePresetPreview.setVisibility(View.VISIBLE);
            themePresetPreview.setPreviewPreset(targetPreset);
        }
        onThemePresetPreviewHover(targetPreset);
        pendingPresetTarget = targetPreset;
        pendingPresetRollback = activeThemePreset;
        pendingPresetToast = "已切换至「" + ThemePreset.label(targetPreset) + "」预设";
        sendControl(buildThemePresetIntent(targetPreset), "正在应用主题预设…");
    }

    private static SurfaceOptions.BackgroundParams presetBackgroundParams(ThemePreset.Extras extras) {
        if (extras.bgTransparency() == 0 && extras.bgBackdropBlur() == 0) {
            return SurfaceOptions.BackgroundParams.STANDARD;
        }
        SurfaceOptions.BackgroundParams std = SurfaceOptions.BackgroundParams.STANDARD;
        return new SurfaceOptions.BackgroundParams(extras.bgTransparency(), std.layerBlur(),
                extras.bgBackdropBlur(), std.brightness(), std.contrast(), std.saturation(), std.blurRadius());
    }

    private Intent buildThemePresetIntent(int preset) {
        ThemePreset.Spec spec = ThemePreset.specFor(preset, ThemePreset.BG_DEFAULT);

        RenderOptions nextRender = new RenderOptions(
                false,
                spec.colorEnabled(),
                spec.colorMode(),
                RenderOptions.DEFAULT_COLOR,
                false,
                java.util.Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new RenderOptions.Override(RenderOptions.INHERIT, RenderOptions.DEFAULT_COLOR,
                                RenderOptions.INHERIT)));

        ThemePreset.Extras extras = ThemePreset.extrasFor(preset);
        SurfaceOptions nextSurface = new SurfaceOptions(
                spec.cards(),
                spec.background(),
                java.util.Collections.nCopies(ThemePreferences.SCOPE_COUNT,
                        new SurfaceOptions.Choice(SurfaceOptions.INHERIT, SurfaceOptions.INHERIT)),
                presetBackgroundParams(extras));

        int nextFollow = spec.lockChargingStyle() == ThemePreset.LOCK_CHARGING_FOLLOW
                ? ThemePreferences.FOLLOW_CHARGING
                : 0;
        boolean nextChibiCharge = spec.lockChargingStyle() == ThemePreset.LOCK_CHARGING_CHIBI;
        boolean supportsZipIcon = GlobalIconStyle.currentIconPackProfile(this).supportsZipStyle();
        int nextIconStyle = supportsZipIcon ? spec.iconStyle() : ThemePreferences.ICON_STYLE_DEFAULT;

        return controlIntent()
                .putExtra(STYLE, spec.style().name())
                .putExtra(BANNER_SYNC, spec.bannerSync())
                .putExtra(VOLUME_STYLE, spec.volumeStyle())
                .putExtra(POWER_SLIDER_STYLE, spec.powerSliderStyle())
                .putExtra(QS_THEME, spec.qsTheme())
                .putExtra(ONGOING_SNOWFLAKES, spec.ongoingSnowflakes())
                .putExtra(NOTIFICATION_DARK_SOLID, spec.notificationDarkSolid())
                .putExtra(TILE_BLUR_STYLE, spec.tileBlurStyle())
                .putExtra(TILE_LIQUID_GLASS, spec.tileLiquidGlass())
                .putExtra(SLIDER_LIQUID_EFFECT, spec.sliderLiquidEffect())
                .putExtra(FLUID_CLOUD_STYLE, spec.fluidCloudStyle())
                .putExtra(LOCK_ISLAND_STYLE, spec.lockIslandStyle())
                .putExtra(DARK_THEME, spec.darkTheme())
                .putExtra(RENDER_OPTIONS, nextRender.encode())
                .putExtra(SURFACE_OPTIONS, nextSurface.encode())
                .putExtra(LOCK_CARD_SHIFT, spec.lockCardShift())
                .putExtra(LOCK_HIGH_REFRESH_RATE, spec.lockHighRefreshRate())
                .putExtra(LOCK_PAGE_BG_SYNC, spec.lockPageBgSync())
                .putExtra(LOCK_CUSTOM_PAGE_BG_SYNC, spec.lockPageBgSync())
                .putExtra(LOCK_CYCLIC_SWIPE, spec.lockCyclicSwipe())
                .putExtra(LOCK_BLANK_TAP_SWITCH, spec.lockBlankTapPages() != 0)
                .putExtra(LOCK_BLANK_TAP_PAGES, spec.lockBlankTapPages())
                .putExtra(CHIBI_WALLPAPER_FOLLOW, spec.chibiWallpaperFollow())
                .putExtra(CARD_CLOCK_THEME_GRADIENT, spec.cardClockThemeGradient())
                .putExtra(BROWSER_HIDE_SEARCH_CARD, spec.browserHideSearchCard())
                .putExtra(OTA_CARD, spec.otaCard())
                .putExtra(LOCK_FOLLOW, nextFollow)
                .putExtra(CHIBI_CHARGE, nextChibiCharge)
                .putExtra(WALLPAPER_EFFECT, spec.wallpaperEffect())
                .putExtra(DESKTOP_BG_MODE, spec.desktopBgMode())
                .putExtra(ICON_STYLE, nextIconStyle)
                .putExtra(QS_CORNER_RADIUS, ThemePreferences.QS_CORNER_DEFAULT)
                .putExtra(LARGE_TILE_GLOW, extras.largeTileGlow())
                .putExtra(CHARACTER_ART, extras.characterArt())
                .putExtra(AUTO_BRIGHTNESS_DIM, extras.autoBrightnessDim())
                .putExtra(MUTE_VOLUME_DIM, extras.muteVolumeDim())
                .putExtra(LOCK_SHORTCUTS, false)
                .putExtra(LOCK_THEME_CHARGING, true)
                .putExtra(LOCK_CUSTOM_PAGE, false)
                .putExtra(LOCK_PANORAMIC_AOD, false)
                .putExtra(LOCK_ENTRY_ANIMATION, true)
                .putExtra(LOCK_WIDGET_STYLE_FOLLOW, extras.lockWidgetStyleFollow())
                .putExtra(LOCK_PAGE_ORDER, ThemePreferences.DEFAULT_LOCK_PAGE_ORDER)
                .putExtra(LOCK_WALLPAPER, 0)
                .putExtra(PHONE_ART, true)
                .putExtra(CHIBI_WALLPAPER_ENABLED, true)
                .putExtra(GLOBAL_ADAPTATION, true)
                .putExtra(FINGERPRINT_THEME, true)
                .putExtra(FINGERPRINT_THEME_STYLE, true)
                .putExtra(FINGERPRINT_ACCENT_FOLLOW, extras.fingerprintAccentFollow())
                .putExtra(THIRD_PARTY_ICON_RADIUS, ThemePreferences.THIRD_PARTY_ICON_RADIUS_DEFAULT)
                .putExtra(THIRD_PARTY_ICON_CROP, ThemePreferences.THIRD_PARTY_ICON_CROP_DEFAULT)
                .putExtra(THIRD_PARTY_ICON_SCALE, ThemePreferences.THIRD_PARTY_ICON_SCALE_DEFAULT)
                .putExtra(THIRD_PARTY_ICON_REMOVE_BG, false)
                .putExtra(ICON_RULES, "")
                .putExtra(THIRD_PARTY_ICON_TINT, ThemePreferences.THIRD_PARTY_ICON_TINT_OFF)
                .putExtra(THIRD_PARTY_ICON_GLOSS_STRENGTH, ThemePreferences.THIRD_PARTY_ICON_GLOSS_STRENGTH_DEFAULT)
                .putExtra(THIRD_PARTY_ICON_GRADIENT_STRENGTH,
                        ThemePreferences.THIRD_PARTY_ICON_GRADIENT_STRENGTH_DEFAULT)
                .putExtra(THIRD_PARTY_ICON_GRADIENT_HUE, ThemePreferences.THIRD_PARTY_ICON_GRADIENT_HUE_DEFAULT)
                .putExtra(WALLPAPER_EFFECT_ENABLED, true)
                .putExtra(PAGE_PRESET_WALLPAPER, 0)
                .putExtra(PAGE_CUSTOM_WALLPAPER_ID, "")
                .putExtra(DESKTOP_BG_PRESET, 0)
                .putExtra(DESKTOP_BG_CUSTOM_ID, "")
                .putExtra(MATERIAL_PARAMS, MaterialParams.STANDARD.encode());
    }

    private final class PresetStagePreviewView extends View {
        private int previewPreset = ThemePreset.NONE;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private final RectF leftCard = new RectF();
        private final Rect leftCardRect = new Rect();
        private final RectF rightTileA = new RectF();
        private final RectF rightTileB = new RectF();
        private final RectF sliderRect = new RectF();
        private final RectF tmpRect = new RectF();
        private final Path clipPath = new Path();
        private final Path leftCardPath = new Path();
        private final float[] leftCorners = new float[4];

        PresetStagePreviewView() {
            super(ControlActivity.this);
            strokePaint.setStyle(Paint.Style.STROKE);
        }

        void setPreviewPreset(int preset) {
            int clamped = ThemePreset.clampStoredPreset(preset);
            if (previewPreset != clamped) {
                previewPreset = clamped;
                invalidate();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            if (width > 0 && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                float longSide = Math.max(dm.widthPixels, dm.heightPixels);
                float shortSide = Math.max(1f, Math.min(dm.widthPixels, dm.heightPixels));
                float landscapeRatio = Math.max(1.6f, Math.min(2.35f, longSide / shortSide));
                setMeasuredDimension(width, Math.round(width / landscapeRatio));
                return;
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        private void drawEffectiveBackdrop(Canvas canvas, int w, int h, Bitmap wallpaper,
                int bgMode, int solidBg, boolean dark) {
            drawPreviewBackdrop(canvas, w, h, wallpaper, paint, tmpRect, bgMode == SurfaceOptions.COLOR,
                    solidBg, ThemePreset.isPresetMode(previewPreset));
            if (bgMode == SurfaceOptions.DEFAULT) {
                paint.setColor(dark ? 0xc2181c2a : 0xd0eef1f7);
                canvas.drawRect(bounds, paint);
            }
        }

        private void drawCardIcon(Canvas canvas, RectF card, int iconStyleMode, boolean glossyGlass,
                int defaultColor, int previewAccent, int themeMid) {
            if (iconStyleMode == ThemePreferences.ICON_STYLE_GRADIENT) {
                float ch = card.height();
                float iconSize = ch * 0.48f;
                float iconX = card.left + ch * 0.22f;
                float iconY = card.top + ch * 0.19f;
                tmpRect.set(iconX, iconY, iconX + iconSize, iconY + iconSize);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
                        themeMid, previewAccent, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(tmpRect, iconSize * 0.30f, iconSize * 0.30f, paint);
                paint.setShader(null);
            } else if (iconStyleMode == ThemePreferences.ICON_STYLE_GLASS) {
                drawStageGlassIcon(canvas, card,
                        glossyGlass ? 0x38ffffff : 0x55ffffff,
                        glossyGlass ? 0xe6ffffff : 0x88ffffff,
                        Math.max(1f, ui.dpF(glossyGlass ? 1.2f : 0.9f)),
                        glossyGlass);
            } else {
                float ch = card.height();
                float iconSize = ch * 0.48f;
                float iconX = card.left + ch * 0.22f;
                float iconY = card.top + ch * 0.19f;
                tmpRect.set(iconX, iconY, iconX + iconSize, iconY + iconSize);
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(defaultColor);
                canvas.drawRoundRect(tmpRect, iconSize * 0.30f, iconSize * 0.30f, paint);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float corner = ui.dpF(15);
            bounds.set(0f, 0f, w, h);
            clipPath.reset();
            clipPath.addRoundRect(bounds, corner, corner, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clipPath);

            boolean presetMode = ThemePreset.isPresetMode(previewPreset);
            MaterialParams mp = !presetMode && materialParams != null ? materialParams : MaterialParams.STANDARD;
            MaterialParams previous = MaterialParams.current();
            MaterialParams.setActive(mp);
            try {
                drawPreset(canvas, w, h, presetMode, mp);
            } finally {
                MaterialParams.setActive(previous);
                canvas.restoreToCount(save);
            }
        }

        private void drawPreset(Canvas canvas, int w, int h, boolean presetMode, MaterialParams mp) {

            int accent = presetMode ? LockWallpaper.clothesColor(currentWallpaperVariant(), ui.dark)
                    : resolveThemeColor();
            int themeRgb = 0xff000000 | (accent & 0x00ffffff);
            int previewAccent = themeRgb;
            if (!ui.dark && Color.luminance(previewAccent) > 0.68f) {
                float[] hsv = new float[3];
                Color.colorToHSV(previewAccent, hsv);
                hsv[1] = Math.max(0.32f, hsv[1]);
                hsv[2] = Math.min(0.76f, hsv[2]);
                previewAccent = Color.HSVToColor(hsv);
            }
            int themeMid = SettingsUi.blend(0xffffffff, previewAccent, 0.72f);
            boolean dark = ui.dark;
            int solidBg = LockWallpaper.resolvePageColor(themeRgb, true, dark);

            final Style cardStyle;
            final int bgMode;
            final boolean qsThemeEnabled;
            final boolean liquidTiles;
            final int iconStyleMode;
            if (previewPreset == ThemePreset.DEFAULT) {
                cardStyle = Style.GLASS;
                bgMode = SurfaceOptions.DEFAULT;
                qsThemeEnabled = false;
                liquidTiles = false;
                iconStyleMode = ThemePreferences.ICON_STYLE_DEFAULT;
            } else if (previewPreset == ThemePreset.SOLID) {
                cardStyle = Style.COLOR;
                bgMode = SurfaceOptions.COLOR;
                qsThemeEnabled = true;
                liquidTiles = false;
                iconStyleMode = ThemePreferences.ICON_STYLE_GRADIENT;
            } else if (previewPreset == ThemePreset.GLASS) {
                cardStyle = Style.FLAT_GLASS;
                bgMode = SurfaceOptions.LOCK;
                qsThemeEnabled = true;
                liquidTiles = false;
                iconStyleMode = ThemePreferences.ICON_STYLE_GLASS;
            } else if (previewPreset == ThemePreset.LIQUID_GLASS) {
                cardStyle = Style.LIQUID_GLASS;
                bgMode = SurfaceOptions.LOCK;
                qsThemeEnabled = true;
                liquidTiles = true;
                iconStyleMode = ThemePreferences.ICON_STYLE_GLASS;
            } else {
                cardStyle = selectedStyle != null
                        ? selectedStyle
                        : ThemePreferences.readModule(ControlActivity.this).style();
                bgMode = surfaces != null ? surfaces.background() : SurfaceOptions.DEFAULT;
                boolean rawQs = !Boolean.FALSE.equals(
                        ThemePreferences.readNotificationOption(ControlActivity.this, QS_THEME));
                qsThemeEnabled = !(cardStyle == Style.OFF && bgMode == SurfaceOptions.DEFAULT) && rawQs;
                liquidTiles = ThemePreferences.readTileLiquidGlass(ControlActivity.this);
                iconStyleMode = ThemePreferences.readIconStyle(ControlActivity.this);
            }

            Bitmap wallpaper = bgMode == SurfaceOptions.COLOR ? null : loadPreviewWallpaper(bgMode, presetMode);
            float padX = w * 0.042f;
            float padY = h * 0.16f;
            float gap = w * 0.035f;
            float leftW = (w - padX * 2f - gap) * 0.60f;
            float rightX = padX + leftW + gap;
            float rightW = w - padX - rightX;

            leftCard.set(padX, padY, padX + leftW, h - padY);
            float cardR = leftCard.height() * 0.22f;
            leftCardRect.set(Math.round(leftCard.left), Math.round(leftCard.top),
                    Math.round(leftCard.right), Math.round(leftCard.bottom));
            leftCardPath.rewind();
            leftCardPath.addRoundRect(leftCardRect.left, leftCardRect.top,
                    leftCardRect.right, leftCardRect.bottom, cardR, cardR, Path.Direction.CW);
            LiquidGlass.setUniformRadius(leftCorners, cardR);

            float tileGap = rightW * 0.10f;
            float sliderH = h * 0.19f;
            float sliderTop = (h - padY) - sliderH;
            float tileSize = Math.min(sliderTop - padY - h * 0.08f, (rightW - tileGap) * 0.5f);
            float tileTop = padY;
            rightTileA.set(rightX, tileTop, rightX + tileSize, tileTop + tileSize);
            rightTileB.set(rightX + tileSize + tileGap, tileTop, rightX + tileSize * 2f + tileGap, tileTop + tileSize);
            sliderRect.set(rightX, sliderTop, rightX + rightW, h - padY);

            // Layer 1: effective stage backdrop
            drawEffectiveBackdrop(canvas, w, h, wallpaper, bgMode, solidBg, dark);

            // Shared solid colors for COLOR card and/or themed tiles
            int solidFill = previewSolidColor(mp, accent, presetMode);
            int solidBorderAlpha = Math.max(0x28, mp.scaleBorderAlpha(0x3a));
            int solidStrokeCol = dark
                    ? (solidBorderAlpha << 24) | 0x00ffffff
                    : (solidBorderAlpha << 24) | (previewAccent & 0x00ffffff);
            boolean darkSolidCard = Color.luminance(0xff000000 | (solidFill & 0x00ffffff)) < 0.45f;
            int solidTextStrong = darkSolidCard ? 0xfff3f5ff : SettingsUi.blend(0xff181d30, previewAccent, 0.42f);
            int solidTextSoft = darkSolidCard ? 0xaadbe0f8 : ((solidTextStrong & 0x00ffffff) | 0x77000000);
            int neutralStrokeCol = dark ? 0x26ffffff : 0x99ffffff;

            // Layer 2: effective left card material
            if (cardStyle == Style.LIQUID_GLASS) {
                boolean refracted = LiquidGlass.drawRefractedBackdrop(canvas, this, leftCardRect,
                        leftCorners, leftCardPath, 6f, 16f, 20f, 0.42f, 255,
                        (recording, padded) -> {
                            drawEffectiveBackdrop(recording, w, h, wallpaper, bgMode, solidBg, dark);
                            return true;
                        });
                LiquidGlass.drawSpecularOverlay(canvas, this, leftCardRect, leftCorners, leftCardPath,
                        true, !refracted, 255, 0x34101826);
                boolean darkTextOnLightBg = bgMode == SurfaceOptions.DEFAULT && !dark;
                drawCardIcon(canvas, leftCard, iconStyleMode, true,
                        darkTextOnLightBg ? 0xffcfd7e6 : 0x99ffffff, previewAccent, themeMid);
                drawStageCardTextBars(canvas, leftCard,
                        darkTextOnLightBg ? 0xff222a3f : 0xf8ffffff,
                        darkTextOnLightBg ? 0x88424d66 : 0xb5ffffff);
            } else if (cardStyle == Style.FLAT_GLASS) {
                LiquidGlass.drawFlatGlassBackdrop(canvas, this, leftCardRect, leftCardPath, 255,
                        (recording, padded) -> {
                            drawEffectiveBackdrop(recording, w, h, wallpaper, bgMode, solidBg, dark);
                            return true;
                        });
                LiquidGlass.drawFlatGlassOverlay(canvas, this, leftCardRect, leftCardPath, 255, false);
                boolean darkTextOnLightBg = bgMode == SurfaceOptions.DEFAULT && !dark;
                drawCardIcon(canvas, leftCard, iconStyleMode, false,
                        darkTextOnLightBg ? 0xffcfd7e6 : 0x88ffffff, previewAccent, themeMid);
                drawStageCardTextBars(canvas, leftCard,
                        darkTextOnLightBg ? 0xff283148 : 0xf0ffffff,
                        darkTextOnLightBg ? 0x884d5870 : 0xa8ffffff);
            } else if (cardStyle == Style.COLOR) {
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(solidFill);
                canvas.drawRoundRect(leftCard, cardR, cardR, paint);
                strokePaint.setShader(null);
                strokePaint.setColor(solidStrokeCol);
                strokePaint.setStrokeWidth(Math.max(1f, ui.dpF(1.1f)));
                canvas.drawRoundRect(leftCard, cardR, cardR, strokePaint);
                drawCardIcon(canvas, leftCard, iconStyleMode, false, previewAccent, previewAccent, themeMid);
                drawStageCardTextBars(canvas, leftCard, solidTextStrong, solidTextSoft);
            } else {
                int cardFill = dark ? 0xcc2c3246 : 0xe8ffffff;
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(cardFill);
                canvas.drawRoundRect(leftCard, cardR, cardR, paint);
                strokePaint.setShader(null);
                strokePaint.setColor(neutralStrokeCol);
                strokePaint.setStrokeWidth(Math.max(1f, ui.dpF(1f)));
                canvas.drawRoundRect(leftCard, cardR, cardR, strokePaint);
                drawCardIcon(canvas, leftCard, iconStyleMode, false,
                        dark ? 0xff495070 : 0xffcfd7e6, previewAccent, themeMid);
                drawStageCardTextBars(canvas, leftCard,
                        dark ? 0xffd5daf0 : 0xff3b4358,
                        dark ? 0x779ca6c8 : 0x666d7894);
            }

            // Layer 3: effective right circular tiles & brightness slider
            if (liquidTiles) {
                int activeDot = qsThemeEnabled && cardStyle == Style.COLOR ? previewAccent : 0xf8ffffff;
                drawLiquidCircleTile(canvas, rightTileA, activeDot);
                drawLiquidCircleTile(canvas, rightTileB, 0xd8eef6ff);
                drawLiquidSliderTrack(canvas, sliderRect, 0.72f);
            } else if (cardStyle == Style.FLAT_GLASS) {
                int tileRim = 0x78ffffff;
                drawCircleTile(canvas, rightTileA, 0x48ffffff, tileRim, 0xf2ffffff);
                drawCircleTile(canvas, rightTileB, 0x2effffff, tileRim, 0xc8ffffff);
                drawSliderTrackWithRim(canvas, sliderRect, 0x2effffff, 0x78ffffff, 0xc8ffffff, 0.58f);
            } else if (cardStyle == Style.COLOR || (qsThemeEnabled && bgMode == SurfaceOptions.COLOR)) {
                drawCircleTile(canvas, rightTileA, previewAccent, solidStrokeCol,
                        Color.luminance(previewAccent) > 0.72f ? 0xff191c2e : Color.WHITE);
                drawCircleTile(canvas, rightTileB, solidFill, solidStrokeCol, solidTextStrong);
                drawSliderTrack(canvas, sliderRect, solidFill, previewAccent, 0.64f);
            } else if (qsThemeEnabled) {
                drawCircleTile(canvas, rightTileA, previewAccent, neutralStrokeCol,
                        Color.luminance(previewAccent) > 0.72f ? 0xff191c2e : Color.WHITE);
                drawCircleTile(canvas, rightTileB, dark ? 0x66363c54 : 0xd8ffffff, neutralStrokeCol,
                        dark ? 0x99c6cce6 : 0x886b7590);
                drawSliderTrack(canvas, sliderRect, dark ? 0x66363c54 : 0xd0e0e6f2, previewAccent, 0.58f);
            } else {
                int sysBlue = dark ? 0xff4b8bff : 0xff2b6ef6;
                drawCircleTile(canvas, rightTileA, sysBlue, dark ? 0x33ffffff : 0x22000000, Color.WHITE);
                drawCircleTile(canvas, rightTileB, dark ? 0x66363c54 : 0xd8ffffff, neutralStrokeCol,
                        dark ? 0x99c6cce6 : 0x886b7590);
                drawSliderTrack(canvas, sliderRect, dark ? 0x66363c54 : 0xd0e0e6f2, sysBlue, 0.56f);
            }

            paint.setShader(null);
            strokePaint.setShader(null);
            strokePaint.setColor(dark ? 0x26ffffff : 0x14000000);
            strokePaint.setStrokeWidth(Math.max(1f, ui.dpF(0.75f)));
            float corner = ui.dpF(15);
            canvas.drawRoundRect(bounds, corner, corner, strokePaint);
        }

        private void drawStageCard(Canvas canvas, RectF card, int fill, int stroke, float strokeW,
                int iconColor, int titleColor, int subColor, boolean gradientIcon, int gradA, int gradB) {
            float r = card.height() * 0.22f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRoundRect(card, r, r, paint);
            strokePaint.setShader(null);
            strokePaint.setColor(stroke);
            strokePaint.setStrokeWidth(strokeW);
            canvas.drawRoundRect(card, r, r, strokePaint);
            float ch = card.height();
            float iconSize = ch * 0.48f;
            float iconX = card.left + ch * 0.22f;
            float iconY = card.top + ch * 0.19f;
            tmpRect.set(iconX, iconY, iconX + iconSize, iconY + iconSize);
            if (gradientIcon) {
                paint.setShader(new LinearGradient(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
                        gradB, gradA, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(tmpRect, iconSize * 0.30f, iconSize * 0.30f, paint);
                paint.setShader(null);
            } else {
                paint.setColor(iconColor);
                canvas.drawRoundRect(tmpRect, iconSize * 0.30f, iconSize * 0.30f, paint);
            }
            drawStageCardTextBars(canvas, card, titleColor, subColor);
        }

        private void drawStageGlassIcon(Canvas canvas, RectF card, int fill, int stroke, float strokeW, boolean glossy) {
            float ch = card.height();
            float iconSize = ch * 0.48f;
            float iconX = card.left + ch * 0.22f;
            float iconY = card.top + ch * 0.19f;
            tmpRect.set(iconX, iconY, iconX + iconSize, iconY + iconSize);
            float iconR = iconSize * 0.30f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRoundRect(tmpRect, iconR, iconR, paint);
            if (glossy) {
                strokePaint.setShader(new LinearGradient(tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom,
                        new int[]{0xf5ffffff, 0x44ffffff, 0xcc8ed8ff}, null, Shader.TileMode.CLAMP));
            } else {
                strokePaint.setShader(null);
                strokePaint.setColor(stroke);
            }
            strokePaint.setStrokeWidth(strokeW);
            canvas.drawRoundRect(tmpRect, iconR, iconR, strokePaint);
            strokePaint.setShader(null);
        }

        private void drawStageCardTextBars(Canvas canvas, RectF card, int titleColor, int subColor) {
            float ch = card.height();
            float iconSize = ch * 0.48f;
            float iconX = card.left + ch * 0.22f;
            float iconY = card.top + ch * 0.19f;
            float textLeft = iconX + iconSize + ch * 0.16f;
            float line1Right = card.right - ch * 0.22f;
            float line2Right = textLeft + (line1Right - textLeft) * 0.66f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(titleColor);
            tmpRect.set(textLeft, iconY + iconSize * 0.16f, line1Right, iconY + iconSize * 0.40f);
            canvas.drawRoundRect(tmpRect, ch * 0.06f, ch * 0.06f, paint);
            paint.setColor(subColor);
            tmpRect.set(textLeft, iconY + iconSize * 0.58f, line2Right, iconY + iconSize * 0.78f);
            canvas.drawRoundRect(tmpRect, ch * 0.05f, ch * 0.05f, paint);
            paint.setColor((subColor & 0x00ffffff) | 0x52000000);
            tmpRect.set(iconX, card.bottom - ch * 0.22f, card.right - ch * 0.22f, card.bottom - ch * 0.12f);
            canvas.drawRoundRect(tmpRect, ch * 0.05f, ch * 0.05f, paint);
        }

        private void drawCircleTile(Canvas canvas, RectF rect, int fill, int stroke, int glyphColor) {
            float r = Math.min(rect.width(), rect.height()) * 0.5f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawCircle(rect.centerX(), rect.centerY(), r, paint);
            strokePaint.setShader(null);
            strokePaint.setColor(stroke);
            strokePaint.setStrokeWidth(Math.max(1f, ui.dpF(0.95f)));
            canvas.drawCircle(rect.centerX(), rect.centerY(), r, strokePaint);
            paint.setColor(glyphColor);
            canvas.drawCircle(rect.centerX(), rect.centerY(), r * 0.30f, paint);
        }

        private void drawLiquidCircleTile(Canvas canvas, RectF rect, int glyphColor) {
            float r = Math.min(rect.width(), rect.height()) * 0.5f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x2cffffff);
            canvas.drawCircle(rect.centerX(), rect.centerY(), r, paint);
            strokePaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{0xf5ffffff, 0x38ffffff, 0xcc8ed8ff}, null, Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(Math.max(1.2f, ui.dpF(1.4f)));
            canvas.drawCircle(rect.centerX(), rect.centerY(), r, strokePaint);
            strokePaint.setShader(null);
            float inset = r * 0.22f;
            tmpRect.set(rect.centerX() - r + inset, rect.centerY() - r + inset,
                    rect.centerX() + r - inset, rect.centerY() + r - inset);
            strokePaint.setColor(0xaaffffff);
            strokePaint.setStrokeWidth(Math.max(0.8f, ui.dpF(1.0f)));
            canvas.drawArc(tmpRect, 200f, 68f, false, strokePaint);
            paint.setColor(glyphColor);
            canvas.drawCircle(rect.centerX(), rect.centerY(), r * 0.30f, paint);
        }

        private void drawSliderTrack(Canvas canvas, RectF rect, int trackColor, int fillColor, float progress) {
            float r = rect.height() * 0.5f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(trackColor);
            canvas.drawRoundRect(rect, r, r, paint);
            tmpRect.set(rect.left, rect.top, rect.left + rect.width() * progress, rect.bottom);
            paint.setColor(fillColor);
            canvas.drawRoundRect(tmpRect, r, r, paint);
        }

        private void drawSliderTrackWithRim(Canvas canvas, RectF rect, int trackColor, int rimColor,
                int fillColor, float progress) {
            drawSliderTrack(canvas, rect, trackColor, fillColor, progress);
            float r = rect.height() * 0.5f;
            strokePaint.setShader(null);
            strokePaint.setColor(rimColor);
            strokePaint.setStrokeWidth(Math.max(1f, ui.dpF(0.95f)));
            canvas.drawRoundRect(rect, r, r, strokePaint);
        }

        private void drawLiquidSliderTrack(Canvas canvas, RectF rect, float progress) {
            float r = rect.height() * 0.5f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x2cffffff);
            canvas.drawRoundRect(rect, r, r, paint);
            tmpRect.set(rect.left, rect.top, rect.left + rect.width() * progress, rect.bottom);
            paint.setColor(0xc8f4fbff);
            canvas.drawRoundRect(tmpRect, r, r, paint);
            strokePaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{0xf5ffffff, 0x38ffffff, 0xcc8ed8ff}, null, Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(Math.max(1.1f, ui.dpF(1.3f)));
            canvas.drawRoundRect(rect, r, r, strokePaint);
            strokePaint.setShader(null);
        }
    }

    private final class ThemePresetPillView extends LinearLayout {
        private static final int PILL_PRESET_COUNT = 4;
        private static final float[] PILL_WEIGHTS = {1.0f, 1.0f, 1.0f, 1.38f};
        private final IntConsumer onSelect;
        private final IntConsumer onPreviewChange;
        private final TextView[] items = new TextView[PILL_PRESET_COUNT];
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint indicatorStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final RectF indicatorRect = new RectF();
        private final int touchSlop;
        private int selectedIndex = ThemePreset.NONE;
        private boolean modifiedCapsule;
        private boolean indicatorVisible;
        private float indicatorLeft;
        private float indicatorRight;
        private ValueAnimator slideAnimator;
        private float downX;
        private boolean dragging;
        private int dragHoverIndex = ThemePreset.NONE;
        private float dragCenterX;
        private boolean controlEnabled = true;

        ThemePresetPillView(IntConsumer onSelect, IntConsumer onPreviewChange) {
            super(ControlActivity.this);
            this.onSelect = onSelect;
            this.onPreviewChange = onPreviewChange;
            this.touchSlop = ViewConfiguration.get(ControlActivity.this).getScaledTouchSlop();
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setWillNotDraw(false);
            int pad = dp(4);
            setPadding(pad, pad, pad, pad);
            trackStrokePaint.setStyle(Paint.Style.STROKE);
            trackStrokePaint.setStrokeWidth(Math.max(1f, ui.dpF(1f)));
            indicatorStrokePaint.setStyle(Paint.Style.STROKE);
            indicatorStrokePaint.setStrokeWidth(Math.max(1f, ui.dpF(0.9f)));
            for (int i = 0; i < PILL_PRESET_COUNT; i++) {
                TextView label = ui.text(ThemePreset.LABELS[i], 14f, ui.secondary);
                label.setGravity(Gravity.CENTER);
                label.setSingleLine(true);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setIncludeFontPadding(false);
                label.setContentDescription(ThemePreset.LABELS[i]);
                label.setClickable(false);
                label.setFocusable(false);
                LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, PILL_WEIGHTS[i]);
                addView(label, lp);
                items[i] = label;
            }
            restyle();
        }

        void setPresetState(int activePreset, int basePreset, boolean animate) {
            int clampedActive = ThemePreset.clampStoredPreset(activePreset);
            int clampedBase = ThemePreset.clampStoredPreset(basePreset);
            int nextIndex;
            boolean nextModified;
            if (ThemePreset.isPresetMode(clampedActive)) {
                nextIndex = clampedActive;
                nextModified = false;
            } else if (clampedActive == ThemePreset.CUSTOM && ThemePreset.isPresetMode(clampedBase)) {
                nextIndex = clampedBase;
                nextModified = true;
            } else {
                nextIndex = ThemePreset.NONE;
                nextModified = false;
            }
            boolean changed = nextIndex != selectedIndex || nextModified != modifiedCapsule;
            int prevIndex = selectedIndex;
            selectedIndex = nextIndex;
            modifiedCapsule = nextModified;
            if (slideAnimator != null) {
                slideAnimator.cancel();
                slideAnimator = null;
            }
            if (nextIndex == ThemePreset.NONE) {
                indicatorVisible = false;
                updateLabelStyles(ThemePreset.NONE);
                invalidate();
                return;
            }
            if (!isLaidOut() || !indicatorVisible || !animate || prevIndex == nextIndex || !changed) {
                indicatorVisible = true;
                snapIndicatorTo(nextIndex);
                updateLabelStyles(nextIndex);
                invalidate();
                return;
            }
            final float startL = indicatorLeft;
            final float startR = indicatorRight;
            final float targetL = items[nextIndex].getLeft();
            final float targetR = items[nextIndex].getRight();
            indicatorVisible = true;
            updateLabelStyles(nextIndex);
            slideAnimator = ValueAnimator.ofFloat(0f, 1f);
            slideAnimator.setDuration(220L);
            slideAnimator.setInterpolator(new DecelerateInterpolator());
            slideAnimator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                indicatorLeft = startL + (targetL - startL) * t;
                indicatorRight = startR + (targetR - startR) * t;
                invalidate();
            });
            slideAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    slideAnimator = null;
                }
            });
            slideAnimator.start();
        }

        private void applyIndicatorColors(boolean draggingNow) {
            trackPaint.setColor(ui.dark ? 0x2effffff : 0x16000000);
            trackStrokePaint.setColor(ui.dark ? 0x34ffffff : 0x1f000000);
            if (modifiedCapsule && !draggingNow) {
                indicatorPaint.setColor(ui.dark ? 0xff52586c : 0xff8d93a3);
                indicatorStrokePaint.setColor(ui.dark ? 0x2cffffff : 0x22ffffff);
            } else {
                indicatorPaint.setColor(ui.accent);
                indicatorStrokePaint.setColor(ui.dark ? 0x33ffffff : 0x26ffffff);
            }
        }

        void restyle() {
            updateLabelStyles(dragging && dragHoverIndex >= 0 ? dragHoverIndex : selectedIndex);
            invalidate();
        }

        @Override
        public void setEnabled(boolean enabled) {
            controlEnabled = enabled;
            super.setEnabled(enabled);
            setAlpha(enabled ? 1f : 0.45f);
            for (TextView item : items) {
                item.setEnabled(enabled);
            }
        }

        private void updateLabelStyles(int activeIndex) {
            applyIndicatorColors(dragging);
            boolean mutedActive = modifiedCapsule && !dragging;
            int activeText = mutedActive
                    ? (ui.dark ? 0xffeef0fa : Color.WHITE)
                    : (Color.luminance(ui.accent) > 0.72f ? 0xff191c2e : Color.WHITE);
            int inactiveText = ui.dark ? 0xccdfe3f5 : 0xbb3d445c;
            for (int i = 0; i < items.length; i++) {
                boolean active = i == activeIndex;
                items[i].setTextColor(active ? activeText : inactiveText);
                items[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            }
        }

        private void snapIndicatorTo(int index) {
            if (index >= 0 && index < items.length) {
                int left = items[index].getLeft();
                int right = items[index].getRight();
                if (right > left) {
                    indicatorLeft = left;
                    indicatorRight = right;
                }
            }
        }

        private int hitIndex(float x) {
            int best = 0;
            float bestDist = Float.MAX_VALUE;
            for (int i = 0; i < items.length; i++) {
                TextView child = items[i];
                if (x >= child.getLeft() && x <= child.getRight()) {
                    return i;
                }
                float center = (child.getLeft() + child.getRight()) * 0.5f;
                float dist = Math.abs(x - center);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = i;
                }
            }
            return best;
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (indicatorVisible && selectedIndex >= 0 && slideAnimator == null && !dragging) {
                snapIndicatorTo(selectedIndex);
            }
            if (r > l && b > t) {
                setSystemGestureExclusionRects(
                        java.util.Collections.singletonList(new Rect(0, 0, r - l, b - t)));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                super.onDraw(canvas);
                return;
            }
            float halfStroke = trackStrokePaint.getStrokeWidth() * 0.5f;
            float radius = h * 0.5f;
            trackRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke);
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);
            canvas.drawRoundRect(trackRect, radius, radius, trackStrokePaint);
            if (indicatorVisible && indicatorRight > indicatorLeft) {
                float top = getPaddingTop();
                float bottom = h - getPaddingBottom();
                float indRadius = (bottom - top) * 0.5f;
                indicatorRect.set(indicatorLeft, top, indicatorRight, bottom);
                canvas.drawRoundRect(indicatorRect, indRadius, indRadius, indicatorPaint);
                float indHalf = indicatorStrokePaint.getStrokeWidth() * 0.5f;
                indicatorRect.inset(indHalf, indHalf);
                canvas.drawRoundRect(indicatorRect, indRadius - indHalf, indRadius - indHalf, indicatorStrokePaint);
            }
            super.onDraw(canvas);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent event) {
            return controlEnabled;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!controlEnabled) {
                return false;
            }
            int action = event.getActionMasked();
            float x = event.getX();
            switch (action) {
                case MotionEvent.ACTION_DOWN -> {
                    downX = x;
                    dragging = false;
                    dragHoverIndex = hitIndex(x);
                    return true;
                }
                case MotionEvent.ACTION_MOVE -> {
                    if (!dragging && Math.abs(x - downX) > touchSlop) {
                        dragging = true;
                        if (slideAnimator != null) {
                            slideAnimator.cancel();
                            slideAnimator = null;
                        }
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        updateLabelStyles(dragHoverIndex);
                    }
                    if (dragging) {
                        int hovered = hitIndex(x);
                        float width = Math.max(items[hovered].getWidth(), 1f);
                        float minCenter = items[0].getLeft() + width * 0.5f;
                        float maxCenter = items[items.length - 1].getRight() - width * 0.5f;
                        dragCenterX = Math.max(minCenter, Math.min(maxCenter, x));
                        indicatorVisible = true;
                        indicatorLeft = dragCenterX - width * 0.5f;
                        indicatorRight = dragCenterX + width * 0.5f;
                        if (hovered != dragHoverIndex) {
                            dragHoverIndex = hovered;
                            updateLabelStyles(hovered);
                            if (onPreviewChange != null) {
                                onPreviewChange.accept(hovered);
                            }
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        }
                        invalidate();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP -> {
                    int target = dragging ? dragHoverIndex : hitIndex(x);
                    boolean wasDragging = dragging;
                    dragging = false;
                    dragHoverIndex = ThemePreset.NONE;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (target >= 0 && target < PILL_PRESET_COUNT) {
                        if (!wasDragging) {
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        }
                        if (target != selectedIndex || modifiedCapsule) {
                            onSelect.accept(target);
                        } else if (wasDragging) {
                            setPresetState(activeThemePreset, baseThemePreset, true);
                            if (onPreviewChange != null) {
                                onPreviewChange.accept(activeThemePreset);
                            }
                        }
                    } else {
                        setPresetState(activeThemePreset, baseThemePreset, true);
                        if (onPreviewChange != null) {
                            onPreviewChange.accept(activeThemePreset);
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL -> {
                    dragging = false;
                    dragHoverIndex = ThemePreset.NONE;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    setPresetState(activeThemePreset, baseThemePreset, true);
                    if (onPreviewChange != null) {
                        onPreviewChange.accept(activeThemePreset);
                    }
                    return true;
                }
                default -> {
                    return super.onTouchEvent(event);
                }
            }
        }
    }
}
