package io.github.notificationglass;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

final class SettingsUi {
    private final Activity activity;
    final int background;
    final int surface;
    final int primary;
    final int secondary;
    final int divider;
    final int popupSurface;
    int accent;
    int selection;
    final boolean dark;
    private final List<View> groupCards = new ArrayList<>();

    SettingsUi(Activity activity) {
        this.activity = activity;
        dark = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        background = dark ? 0xff14151e : 0xfff4f5f9;
        surface = dark ? 0xff212331 : 0xffffffff;
        popupSurface = dark ? 0xff282b3b : 0xffffffff;
        primary = dark ? 0xffeff0ff : 0xff191c2e;
        secondary = dark ? 0xffa8acd0 : 0xff6e7387;
        divider = dark ? 0x1affffff : 0x12000000;
        accent = dark ? 0xffc1caff : 0xff344c9c;
        selection = dark ? 0xff343d65 : 0xffe4e9ff;
    }

    void setThemeColor(int rawRgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(0xff000000 | (rawRgb & 0xffffff), hsv);
        if (dark) {
            hsv[1] = Math.max(0.35f, Math.min(0.72f, hsv[1]));
            hsv[2] = Math.max(0.76f, Math.min(0.94f, hsv[2]));
            accent = Color.HSVToColor(hsv);
            selection = blend(surface, accent, 0.24f);
        } else {
            hsv[1] = Math.max(0.42f, Math.min(0.88f, hsv[1]));
            hsv[2] = Math.max(0.36f, Math.min(0.72f, hsv[2]));
            accent = Color.HSVToColor(hsv);
            selection = blend(surface, accent, 0.14f);
        }
    }

    void setMonochromeTheme() {
        accent = dark ? 0xfff0f2f8 : 0xff191c2e;
        selection = dark ? 0xff323546 : 0xffeaecf2;
    }

    static int blend(int base, int overlay, float ratio) {
        float inverse = 1f - ratio;
        int r = Math.round(Color.red(base) * inverse + Color.red(overlay) * ratio);
        int g = Math.round(Color.green(base) * inverse + Color.green(overlay) * ratio);
        int b = Math.round(Color.blue(base) * inverse + Color.blue(overlay) * ratio);
        return Color.rgb(r, g, b);
    }

    int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    float dpF(float value) {
        return value * activity.getResources().getDisplayMetrics().density;
    }

    void enableEdgeToEdge() {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp != null) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
    }

    void styleEdgeToEdgeBars(boolean lightStatusBars, boolean lightNavBars) {
        Window window = activity.getWindow();
        if (window == null || window.peekDecorView() == null) {
            return;
        }
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int appearance = (lightStatusBars ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (lightNavBars ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
            controller.setSystemBarsAppearance(appearance, mask);
        }
    }

    void styleWindowBars() {
        styleWindowBars(background, !dark);
    }

    void styleWindowBars(int barColor, boolean lightBars) {
        Window window = activity.getWindow();
        if (window == null || window.peekDecorView() == null) {
            return;
        }
        window.setStatusBarColor(barColor);
        window.setNavigationBarColor(barColor);
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(lightBars ? mask : 0, mask);
        }
    }

    void styleCards(int cardColor) {
        for (View card : groupCards) {
            card.setBackground(shape(cardColor, 22));
        }
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout horizontal() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    LinearLayout body() {
        LinearLayout content = column();
        content.setPadding(dp(16), dp(8), dp(16), dp(24));
        return content;
    }

    ScrollView scroll(LinearLayout content) {
        ScrollView view = new ScrollView(activity);
        view.setFillViewport(true);
        view.setVerticalScrollBarEnabled(false);
        view.addView(content);
        return view;
    }

    LinearLayout group(LinearLayout content) {
        LinearLayout card = column();
        card.setBackground(shape(surface, 22));
        card.setPadding(dp(14), dp(4), dp(14), dp(4));
        LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-1, -2);
        placement.bottomMargin = dp(12);
        content.addView(card, placement);
        groupCards.add(card);
        return card;
    }

    TextView text(String label, float size, int color) {
        TextView view = new TextView(activity);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    TextView heading(String label) {
        TextView view = text(label, 14, accent);
        view.setTypeface(null, Typeface.BOLD);
        view.setPadding(dp(6), dp(8), dp(6), dp(6));
        view.setAccessibilityHeading(true);
        return view;
    }

    void summary(LinearLayout parent, String label) {
        TextView view = text(label, 14, secondary);
        view.setPadding(0, dp(7), 0, dp(12));
        parent.addView(view);
    }

    View divider() {
        return divider(4);
    }

    View divider(int startMarginDp) {
        View line = new View(activity);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(dpF(0.75f))));
        params.setMarginStart(dp(startMarginDp));
        params.setMarginEnd(dp(4));
        line.setLayoutParams(params);
        return line;
    }

    FrameLayout iconBadge(int iconRes, int bgColor, int iconColor, int boxDp, int iconDp, int radiusDp) {
        FrameLayout box = new FrameLayout(activity);
        box.setBackground(shape(bgColor, radiusDp));
        ImageView image = new ImageView(activity);
        image.setImageResource(iconRes);
        image.setImageTintList(ColorStateList.valueOf(iconColor));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER);
        box.addView(image, iconLp);
        box.setLayoutParams(new LinearLayout.LayoutParams(dp(boxDp), dp(boxDp)));
        return box;
    }

    Drawable ripple(int radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(selection), null, shape(0xffffffff, radiusDp));
    }

    void styleSwitchColors(Switch toggle) {
        int offTrack = dark ? 0xff3b3f52 : 0xffd5d8e2;
        int disabledOffTrack = dark ? 0xff2b2e3d : 0xffe4e6ee;
        int disabledOnTrack = blend(surface, accent, 0.45f);
        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{-android.R.attr.state_enabled, android.R.attr.state_checked},
                capsuleTrack(disabledOnTrack));
        track.addState(new int[]{-android.R.attr.state_enabled}, capsuleTrack(disabledOffTrack));
        track.addState(new int[]{android.R.attr.state_checked}, capsuleTrack(accent));
        track.addState(new int[]{}, capsuleTrack(offTrack));

        int onThumb = Color.luminance(accent) > 0.72f ? 0xff191c2e : 0xffffffff;
        int offThumb = dark ? 0xffe2e5f0 : 0xffffffff;
        int disabledThumb = dark ? 0xff9aa0b8 : 0xfff7f8fb;
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{-android.R.attr.state_enabled}, capsuleThumb(disabledThumb));
        thumb.addState(new int[]{android.R.attr.state_checked}, capsuleThumb(onThumb));
        thumb.addState(new int[]{}, capsuleThumb(offThumb));

        toggle.setTrackDrawable(track);
        toggle.setThumbDrawable(thumb);
        toggle.setTrackTintList(null);
        toggle.setThumbTintList(null);
        toggle.setShowText(false);
        toggle.setSwitchMinWidth(dp(46));
    }

    private GradientDrawable capsuleTrack(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dpF(13));
        d.setSize(dp(46), dp(26));
        return d;
    }

    private LayerDrawable capsuleThumb(int color) {
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        int size = dp(20);
        int inset = dp(3);
        circle.setSize(size, size);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{circle});
        layer.setLayerInset(0, inset, inset, inset, inset);
        layer.setLayerSize(0, size, size);
        return layer;
    }

    void styleSliderColors(SeekBar slider) {
        ColorStateList active = ColorStateList.valueOf(accent);
        slider.setProgressTintList(active);
        slider.setThumbTintList(active);
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(dark ? 0xff363a4d : 0xffe2e5ef));
    }

    Button action(String label, Runnable action) {
        Button row = new Button(activity);
        row.setAllCaps(false);
        row.setText(label);
        row.setTextSize(16);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.setMinHeight(dp(52));
        row.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{dark ? 0xff858aa3 : 0xff777d92, primary}));
        row.setBackground(ripple(12));
        row.setOnClickListener(v -> action.run());
        return row;
    }

    void addRow(LinearLayout parent, Button row) {
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    GradientDrawable dock() {
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0xe82a2c3c, 0xf21e202d} : new int[]{0xf7ffffff, 0xeef5f6fc});
        background.setCornerRadius(dp(30));
        background.setStroke(Math.max(1, dp(1)), dark ? 0x26ffffff : 0x16000000);
        return background;
    }

    void icon(TextView view, int resource, int size, Integer tint, boolean above) {
        Drawable icon = activity.getDrawable(resource);
        if (icon == null) {
            return;
        }
        icon = icon.mutate();
        icon.setBounds(0, 0, dp(size), dp(size));
        if (tint != null) {
            icon.setTint(tint);
        }
        view.setCompoundDrawablePadding(dp(above ? 3 : 10));
        view.setCompoundDrawablesRelative(above ? null : icon, above ? icon : null, null, null);
    }

    LinearLayout toolbar(TextView title, View up) {
        LinearLayout header = horizontal();
        header.setPadding(dp(16), dp(10), dp(16), dp(8));
        header.setMinimumHeight(dp(58));
        if (up != null) {
            LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(dp(40), dp(40));
            backParams.setMarginEnd(dp(10));
            header.addView(up, backParams);
        }
        title.setTypeface(null, Typeface.BOLD);
        title.setAccessibilityHeading(true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        return header;
    }

    record ChoiceList(String[] items, int selectedIndex, boolean[] enabledMask) {
    }

    interface CascadingListener {
        ChoiceList subChoices(int parentIndex);
        void onSubSelect(int parentIndex, int childIndex);
    }

    private static final int MAX_CHOICE_ROWS = 5;

    PopupWindow showChoicePopup(View anchor, String[] items, int selectedIndex,
            boolean[] enabledMask, IntConsumer onSelect) {
        LinearLayout card = popupCardContainer();
        PopupWindow popup = createPopup(card);
        ScrollView scroller = buildChoiceList(card, items, selectedIndex, enabledMask, 156, null, index -> {
            popup.dismiss();
            onSelect.accept(index);
        });
        showAnchoredPopup(popup, card, scroller, anchor);
        return popup;
    }

    PopupWindow showCascadingChoicePopup(View anchor, String[] parentItems,
            boolean[] parentEnabledMask, CascadingListener listener) {
        View root = activity.getWindow().getDecorView();
        int winW = root.getWidth() > 0 ? root.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int winH = root.getHeight() > 0 ? root.getHeight()
                : activity.getResources().getDisplayMetrics().heightPixels;
        int margin = dp(14);
        int gap = dp(8);
        int maxHalfW = Math.max(1, (winW - margin * 2 - gap) / 2);
        Rect visible = new Rect();
        root.getWindowVisibleDisplayFrame(visible);
        int[] rootLocation = new int[2];
        root.getLocationOnScreen(rootLocation);
        int top = visible.isEmpty() ? margin : Math.max(0, visible.top - rootLocation[1]) + margin;
        int bottom = visible.isEmpty() ? winH - margin : Math.min(winH, visible.bottom - rootLocation[1]) - margin;
        int maxH = Math.max(1, Math.round((bottom - top) * 0.68f));

        FrameLayout overlay = new FrameLayout(activity);
        PopupWindow popup = new PopupWindow(overlay, winW, winH, true);
        popup.setOutsideTouchable(true);
        popup.setClippingEnabled(false);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        overlay.setOnClickListener(v -> popup.dismiss());

        LinearLayout secondaryCard = popupCardContainer();
        secondaryCard.setClickable(true);
        List<TextView> parentRows = new ArrayList<>();
        final View[] activeSub = new View[1];
        final int[] activeParent = {-1};

        ScrollView parentScroller = buildChoiceList(
                secondaryCard, parentItems, -1, parentEnabledMask, 148, parentRows::add, parentIndex -> {
            if (activeParent[0] == parentIndex && activeSub[0] != null) {
                overlay.removeView(activeSub[0]);
                activeSub[0] = null;
                activeParent[0] = -1;
                styleChoiceRow(parentRows.get(parentIndex), false);
                return;
            }
            activeParent[0] = parentIndex;
            for (int i = 0; i < parentRows.size(); i++) {
                styleChoiceRow(parentRows.get(i), i == parentIndex);
            }
            if (activeSub[0] != null) {
                overlay.removeView(activeSub[0]);
            }
            ChoiceList sub = listener.subChoices(parentIndex);
            LinearLayout tertiaryCard = popupCardContainer();
            tertiaryCard.setClickable(true);
            ScrollView childScroller = buildChoiceList(tertiaryCard, sub.items(), sub.selectedIndex(),
                    sub.enabledMask(), 140, null, childIndex -> {
                        popup.dismiss();
                        listener.onSubSelect(parentIndex, childIndex);
                    });
            int childH = measureChoiceCardHeight(tertiaryCard, childScroller, maxHalfW, maxH);
            int childW = Math.min(maxHalfW, Math.max(tertiaryCard.getMeasuredWidth(), dp(140)));
            FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(childW, childH, Gravity.TOP | Gravity.LEFT);
            subLp.leftMargin = secondaryCard.getLeft() - gap - childW;
            subLp.topMargin = cascadingChildTop(overlay, parentRows.get(parentIndex), childH, top, bottom);
            activeSub[0] = tertiaryCard;
            overlay.addView(tertiaryCard, subLp);
        });
        parentScroller.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
            View child = activeSub[0];
            if (child == null) {
                return;
            }
            TextView row = parentRows.get(activeParent[0]);
            if (!row.getLocalVisibleRect(new Rect())) {
                overlay.removeView(child);
                activeSub[0] = null;
                activeParent[0] = -1;
                styleChoiceRow(row, false);
                return;
            }
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) child.getLayoutParams();
            params.topMargin = cascadingChildTop(overlay, row, params.height, top, bottom);
            child.setLayoutParams(params);
        });

        int parentH = measureChoiceCardHeight(secondaryCard, parentScroller, maxHalfW, maxH);
        int parentW = Math.min(maxHalfW, Math.max(secondaryCard.getMeasuredWidth(), dp(148)));
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int parentX = Math.max(margin, winW - margin - parentW);
        int anchorTop = loc[1] - rootLocation[1];
        int yBelow = anchorTop + anchor.getHeight() - dp(4);
        int parentY = (yBelow + parentH <= bottom)
                ? yBelow
                : anchorTop - parentH + dp(4);

        FrameLayout.LayoutParams secLp = new FrameLayout.LayoutParams(parentW, parentH, Gravity.TOP | Gravity.LEFT);
        secLp.leftMargin = parentX;
        secLp.topMargin = Math.max(top, Math.min(parentY, bottom - parentH));
        overlay.addView(secondaryCard, secLp);

        popup.showAtLocation(root, Gravity.TOP | Gravity.START, 0, 0);
        return popup;
    }

    private int cascadingChildTop(View overlay, View row, int height, int top, int bottom) {
        int[] location = new int[2];
        row.getLocationOnScreen(location);
        int rowTop = location[1];
        overlay.getLocationOnScreen(location);
        return Math.max(top, Math.min(rowTop - location[1] - dp(8), bottom - height));
    }

    private ScrollView buildChoiceList(LinearLayout card, String[] items, int selectedIndex,
            boolean[] enabledMask, int minWidthDp, Consumer<TextView> collect, IntConsumer onSelect) {
        ScrollView scroller = new ScrollView(activity);
        boolean scrollable = items.length > MAX_CHOICE_ROWS;
        scroller.setVerticalScrollBarEnabled(scrollable);
        LinearLayout list = column();
        if (scrollable) {
            int barWidth = dp(4);
            scroller.setScrollbarFadingEnabled(false);
            scroller.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
            scroller.setScrollBarSize(barWidth);
            GradientDrawable thumb = new GradientDrawable();
            thumb.setColor((accent & 0x00ffffff) | 0x8c000000);
            thumb.setCornerRadius(barWidth / 2f);
            thumb.setSize(barWidth, dp(24));
            GradientDrawable track = new GradientDrawable();
            track.setColor(dark ? 0x1fffffff : 0x14000000);
            track.setCornerRadius(barWidth / 2f);
            track.setSize(barWidth, 0);
            scroller.setVerticalScrollbarThumbDrawable(thumb);
            scroller.setVerticalScrollbarTrackDrawable(track);
            list.setPaddingRelative(0, 0, dp(8), 0);
        }
        scroller.addView(list);
        card.addView(scroller);

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            boolean enabled = enabledMask == null || (i < enabledMask.length && enabledMask[i]);
            boolean selected = i == selectedIndex;
            TextView row = text(items[i], 15, selected ? accent : primary);
            row.setMinWidth(dp(minWidthDp));
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            styleChoiceRow(row, selected);
            if (collect != null) {
                collect.accept(row);
            }
            if (!enabled) {
                row.setAlpha(0.38f);
                row.setEnabled(false);
            } else {
                row.setOnClickListener(v -> onSelect.accept(index));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) {
                lp.topMargin = dp(2);
            }
            list.addView(row, lp);
        }
        return scroller;
    }

    private int measureChoiceCardHeight(ViewGroup card, ScrollView scroller, int maxWidth, int maxAllowedHeight) {
        card.measure(
                View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int desiredH = card.getMeasuredHeight();
        if (scroller != null && scroller.getChildCount() > 0 && scroller.getChildAt(0) instanceof LinearLayout list
                && list.getChildCount() > MAX_CHOICE_ROWS) {
            int rowsH = list.getPaddingTop() + list.getPaddingBottom();
            for (int i = 0; i < MAX_CHOICE_ROWS; i++) {
                View child = list.getChildAt(i);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                rowsH += child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
            }
            desiredH = card.getPaddingTop() + card.getPaddingBottom() + rowsH;
        }
        return Math.min(desiredH, maxAllowedHeight);
    }

    private void styleChoiceRow(TextView row, boolean selected) {
        row.setTextColor(selected ? accent : primary);
        row.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        row.setBackground(selected ? shape(selection, 12) : ripple(12));
    }

    private LinearLayout popupCardContainer() {
        LinearLayout card = column();
        GradientDrawable bg = shape(popupSurface, 18);
        bg.setStroke(Math.max(1, dp(1)), dark ? 0x26ffffff : 0x12000000);
        card.setBackground(bg);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        card.setElevation(dp(12));
        return card;
    }

    private PopupWindow createPopup(View content) {
        PopupWindow popup = new PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setOutsideTouchable(true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(dp(12));
        return popup;
    }

    private void showAnchoredPopup(PopupWindow popup, ViewGroup card, ScrollView scroller, View anchor) {
        View root = activity.getWindow().getDecorView();
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int margin = dp(16);
        int maxH = Math.round(screenH * 0.56f);
        int height = measureChoiceCardHeight(card, scroller, screenW - margin * 2, maxH);
        if (card.getChildCount() >= 3 && card.getMeasuredHeight() >= maxH) {
            View first = card.getChildAt(0);
            int otherH = dp(16);
            for (int i = 1; i < card.getChildCount(); i++) {
                otherH += card.getChildAt(i).getMeasuredHeight();
            }
            first.getLayoutParams().height = Math.max(dp(120), maxH - otherH);
        }
        int width = Math.max(card.getMeasuredWidth(), dp(168));
        popup.setWidth(width);
        popup.setHeight(height);

        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int x = loc[0] + anchor.getWidth() - width - dp(4);
        x = Math.max(margin, Math.min(x, screenW - width - margin));
        int yBelow = loc[1] + anchor.getHeight() - dp(4);
        int y = (yBelow + height <= screenH - margin)
                ? yBelow
                : Math.max(margin, loc[1] - height + dp(4));
        popup.showAtLocation(root, Gravity.TOP | Gravity.START, x, y);
    }
}
