package io.github.notificationglass;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

public final class LockArtworkHome extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SettingsUi ui = new SettingsUi(this);
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.background);
        root.addView(ui.toolbar(ui.text("锁屏外观", 23, ui.primary), null));
        LinearLayout body = ui.body();
        LinearLayout group = ui.group(body);
        ui.addRow(group, ui.action("自定义锁屏 Logo", () -> openArtwork(LockArtworkProvider.LOGO)));
        ui.addRow(group, ui.action("自定义锁屏手机图案", () -> openArtwork(LockArtworkProvider.PHONE)));
        ui.summary(body, "在 LSPosed 中启用本模块，勾选系统界面，重启系统界面后生效。");
        root.addView(ui.scroll(body), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void openArtwork(String page) {
        startActivity(new Intent(this, LockArtworkActivity.class).putExtra(LockArtworkActivity.PAGE, page));
    }
}
