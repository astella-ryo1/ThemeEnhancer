package io.github.notificationglass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.util.function.Consumer;

final class LockArtworkOwner {
    static final String MAIN_PACKAGE = "io.github.themeenhancer";
    static final String STANDALONE_PACKAGE = "io.github.notificationglass.lockartwork";
    static final String SYSTEM_UI = "com.android.systemui";

    static Uri uri(String packageName) {
        return Uri.parse("content://" + packageName + ".lock_art");
    }

    static boolean isInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName,
                    PackageManager.MATCH_DIRECT_BOOT_AWARE | PackageManager.MATCH_DIRECT_BOOT_UNAWARE);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    static boolean isManagedByStandalone(Context context) {
        return MAIN_PACKAGE.equals(context.getPackageName()) && isInstalled(context, STANDALONE_PACKAGE);
    }

    static BroadcastReceiver watchStandalone(Context context, Consumer<Boolean> update) {
        IntentFilter events = new IntentFilter();
        events.addAction(Intent.ACTION_PACKAGE_ADDED);
        events.addAction(Intent.ACTION_PACKAGE_REMOVED);
        events.addAction(Intent.ACTION_PACKAGE_REPLACED);
        events.addDataScheme("package");
        events.addDataSchemeSpecificPart(STANDALONE_PACKAGE, android.os.PatternMatcher.PATTERN_LITERAL);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context receiverContext, Intent intent) {
                if (!Intent.ACTION_PACKAGE_REMOVED.equals(intent.getAction())
                        || !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                    update.accept(isInstalled(context, STANDALONE_PACKAGE));
                }
            }
        };
        context.registerReceiver(receiver, events, Context.RECEIVER_EXPORTED);
        update.accept(isInstalled(context, STANDALONE_PACKAGE));
        return receiver;
    }
}
