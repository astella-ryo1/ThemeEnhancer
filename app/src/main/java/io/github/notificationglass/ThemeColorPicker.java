package io.github.notificationglass;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.IntConsumer;

final class ThemeColorPicker {
    static void show(Context context, int initial, IntConsumer save) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        float density = context.getResources().getDisplayMetrics().density;
        int padding = Math.round(24 * density);
        content.setPadding(padding, padding, padding, padding);
        View swatch = new View(context);
        content.addView(swatch, new LinearLayout.LayoutParams(-1, Math.round(48 * density)));
        EditText hex = new EditText(context);
        hex.setSingleLine();
        hex.setHint("#RRGGBB");
        content.addView(hex);
        String[] labels = {"色相", "饱和度", "亮度"};
        SeekBar[] sliders = new SeekBar[labels.length];
        float[] hsv = new float[3];
        boolean[] syncing = {false};
        for (int i = 0; i < sliders.length; i++) {
            TextView label = new TextView(context);
            label.setText(labels[i]);
            content.addView(label);
            SeekBar slider = new SeekBar(context);
            slider.setMax(i == 0 ? 359 : 100);
            slider.setContentDescription(labels[i]);
            sliders[i] = slider;
            content.addView(slider);
        }
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("自定义主题色")
                .setView(scroll).setNegativeButton("取消", null).setPositiveButton("保存", null).create();
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) {
                int color = parse(text.toString());
                boolean valid = color >= 0;
                Button confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (confirm != null) {
                    confirm.setEnabled(valid);
                }
                if (valid) {
                    swatch.setBackgroundColor(color | 0xff000000);
                    if (!syncing[0]) {
                        Color.colorToHSV(color | 0xff000000, hsv);
                        sliders[0].setProgress(Math.min(359, Math.round(hsv[0])));
                        sliders[1].setProgress(Math.round(hsv[1] * 100));
                        sliders[2].setProgress(Math.round(hsv[2] * 100));
                    }
                }
            }
        });
        for (SeekBar slider : sliders) {
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (fromUser) {
                        hsv[0] = sliders[0].getProgress();
                        hsv[1] = sliders[1].getProgress() / 100f;
                        hsv[2] = sliders[2].getProgress() / 100f;
                        syncing[0] = true;
                        hex.setText(label(Color.HSVToColor(hsv)));
                        syncing[0] = false;
                    }
                }
            });
        }
        dialog.show();
        hex.setText(label(initial));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int color = parse(hex.getText().toString());
            if (color >= 0) {
                dialog.dismiss();
                save.accept(color);
            }
        });
    }

    static String label(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    private static int parse(String value) {
        String text = value.trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        return text.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(text, 16) : -1;
    }
}
