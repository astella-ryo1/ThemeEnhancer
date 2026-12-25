package io.github.notificationglass;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Process;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class ScopeRestarter extends BroadcastReceiver {
    private final Handler main;
    private final Method getService;
    private final Method stopApp;
    private final Method killApp;
    private final Method sendingUserId;
    private final AtomicBoolean restartPending = new AtomicBoolean();

    private static Method findKillApplication(Class<?> serviceClass) {
        Method fourArg = null;
        for (Method candidate : serviceClass.getDeclaredMethods()) {
            if (!"killApplication".equals(candidate.getName())) {
                continue;
            }
            Class<?>[] params = candidate.getParameterTypes();
            if (params.length == 5 && params[0] == String.class && params[1] == int.class
                    && params[2] == int.class && params[3] == String.class && params[4] == int.class) {
                candidate.setAccessible(true);
                return candidate;
            }
            if (params.length == 4 && params[0] == String.class && params[1] == int.class
                    && params[2] == int.class && params[3] == String.class) {
                candidate.setAccessible(true);
                fourArg = candidate;
            }
        }
        return fourArg;
    }

    private ScopeRestarter(Context app, Method getService, Method stopApp, Method killApp, Method sendingUserId) {
        main = new Handler(app.getMainLooper());
        this.getService = getService;
        this.stopApp = stopApp;
        this.killApp = killApp;
        this.sendingUserId = sendingUserId;
    }

    static void install(ClassLoader loader, String applicationClass) {
        try {
            Method onCreate = GlassModule.exact(GlassModule.load(loader, applicationClass), "onCreate");
            Method getService = GlassModule.exact(ActivityManager.class, "getService");
            Class<?> serviceClass = getService.getReturnType();
            Method stopApp = GlassModule.exact(serviceClass, "stopAppForUser", String.class, int.class);
            Method killApp = findKillApplication(serviceClass);
            Method sendingUserId = GlassModule.exact(BroadcastReceiver.class, "getSendingUserId");
            XC_MethodHook.Unhook hook = XposedBridge.hookMethod(onCreate, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.hasThrowable()) {
                        return;
                    }
                    Context app = (Context) param.thisObject;
                    try {
                        app.registerReceiver(new ScopeRestarter(app, getService, stopApp, killApp, sendingUserId),
                                new IntentFilter(ControlActivity.RESTART), ControlActivity.PERMISSION,
                                null, Context.RECEIVER_EXPORTED);
                    } catch (Throwable error) {
                        XposedBridge.log(error);
                    }
                }
            });
            if (hook == null) {
                XposedBridge.log("NotificationGlass: scope restart hook unavailable");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
        }
    }

    static boolean isRestartableScope(String packageName) {
        return isRestartableScope(packageName, ThemePreferences.modificationScopeIndex(packageName) >= 0);
    }

    static boolean isRestartableScope(String packageName, boolean isModificationScope) {
        return isModificationScope
                || UxDesignApplyGuard.PACKAGE.equals(packageName)
                || ThemeStoreApplyGuard.PACKAGE.equals(packageName);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!isOrderedBroadcast() || !ControlActivity.RESTART.equals(intent.getAction())) {
            return;
        }
        if (restartPending.get()) {
            setResultData("正在处理上一条重启请求。");
            return;
        }
        String[] requested = intent.getStringArrayExtra(ControlActivity.RESTART_PACKAGES);
        if (requested == null || requested.length == 0) {
            setResultData("请至少勾选一个作用域。");
            return;
        }
        Set<String> packages = new LinkedHashSet<>();
        for (String name : requested) {
            if (!isRestartableScope(name)) {
                setResultData("重启请求含有无效的作用域。");
                return;
            }
            packages.add(name);
        }
        int user;
        try {
            user = (int) sendingUserId.invoke(this);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            XposedBridge.log(error);
            setResultData("无法确认重启请求所属的用户。");
            return;
        }
        if (user < 0) {
            setResultData("无法确认重启请求所属的用户。");
            return;
        }

        boolean restartSystemUi = packages.remove(ControlActivity.SYSTEM_UI);
        if (!restartPending.compareAndSet(false, true)) {
            setResultData("正在处理上一条重启请求。");
            return;
        }
        final PendingResult result;
        try {
            result = goAsync();
        } catch (Throwable error) {
            restartPending.set(false);
            throw error;
        }
        if (result == null) {
            restartPending.set(false);
            setResultData("无法开始处理重启请求。");
            return;
        }
        AtomicBoolean finished = new AtomicBoolean();
        try {
            new Thread(() -> {
                String message = "处理重启请求时发生异常。";
                boolean doRestart = false;
                try {
                    message = stopApps(packages, user, restartSystemUi);
                    doRestart = restartSystemUi;
                } catch (Throwable error) {
                    XposedBridge.log(error);
                } finally {
                    final String finalMessage = message;
                    final boolean finalRestart = doRestart;
                    boolean posted = false;
                    try {
                        posted = main.post(() -> finish(result, finished, finalMessage, finalRestart));
                    } catch (Throwable error) {
                        XposedBridge.log(error);
                    }
                    if (!posted) {
                        finish(result, finished, finalMessage, finalRestart);
                    }
                }

            }, "NotificationGlassScopeRestart").start();
        } catch (Throwable error) {
            XposedBridge.log(error);
            finish(result, finished, "无法开始处理重启请求。", false);
        }
    }

    private String stopApps(Set<String> packages, int user, boolean restartSystemUi) {
        List<String> failed = new ArrayList<>();
        if (!packages.isEmpty()) {
            try {
                Object service = getService.invoke(null);
                for (String name : packages) {
                    try {
                        if (PhoneSettingsBackgrounds.PACKAGE.equals(name)) {
                            failed.add("电话服务（需由电话进程自重启）");
                        } else {
                            stopApp.invoke(service, name, user);
                        }
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        failed.add(name);
                        XposedBridge.log(error);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                failed.addAll(packages);
                XposedBridge.log(error);
            }
        }
        List<String> messages = new ArrayList<>();
        if (packages.size() > failed.size()) {
            messages.add("已停止 " + (packages.size() - failed.size()) + " 个应用，下次进入时重新启动。");
        }
        if (!failed.isEmpty()) {
            messages.add("处理失败：" + String.join("、", failed) + "。");
        }
        if (restartSystemUi) {
            messages.add("系统界面即将重启，并重新读取模块开关和通知样式。");
        }
        return String.join("\n", messages);
    }

    private void finish(PendingResult result, AtomicBoolean finished, String message, boolean restartSystemUi) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        try {
            result.setResult(Activity.RESULT_OK, message, null);
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        try {
            result.finish();
        } catch (Throwable error) {
            XposedBridge.log(error);
        }
        if (restartSystemUi) {
            // Deliver the ordered broadcast result before Android restarts its persistent UI process.
            boolean scheduled = false;
            try {
                scheduled = main.postDelayed(() -> Process.killProcess(Process.myPid()), 800);
            } catch (Throwable error) {
                XposedBridge.log(error);
            }
            if (!scheduled) {
                restartPending.set(false);
            }
        } else {
            restartPending.set(false);
        }
    }
}
