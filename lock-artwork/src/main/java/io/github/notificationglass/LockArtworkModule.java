package io.github.notificationglass;

import android.content.Context;
import android.os.Build;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public final class LockArtworkModule implements IXposedHookLoadPackage {
    @Override public void handleLoadPackage(LoadPackageParam param) {
        if (!LockArtworkOwner.SYSTEM_UI.equals(param.packageName)
                || !LockArtworkOwner.SYSTEM_UI.equals(param.processName)) {
            return;
        }
        if (!"PYK110".equals(Build.MODEL) || !"PYK110_17.0.1.201(CN01)".equals(Build.DISPLAY)) {
            XposedBridge.log("LockArtwork: running on untested device/build "
                    + Build.MODEL + " / " + Build.DISPLAY
                    + " (tested on PYK110_17.0.1.201(CN01))");
        }
        try {
            ClassLoader loader = param.classLoader;
            LockArtwork artwork = new LockArtwork(LockArtworkOwner.STANDALONE_PACKAGE, () -> true, () -> true, () -> {});
            Class<?> app = Class.forName("com.android.systemui.application.impl.SystemUIApplicationImpl", false, loader);
            XC_MethodHook.Unhook initialization = XposedBridge.hookMethod(LockArtwork.exact(app, "onCreate"),
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam hook) {
                            artwork.initialize((Context) hook.thisObject);
                        }
                    });
            if (initialization == null) {
                throw new IllegalStateException("Could not initialize Lock Artwork");
            }
            try {
                artwork.install(loader);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                initialization.unhook();
                throw error;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log("Lock Artwork: hooks unavailable");
            XposedBridge.log(error);
        }
    }
}
