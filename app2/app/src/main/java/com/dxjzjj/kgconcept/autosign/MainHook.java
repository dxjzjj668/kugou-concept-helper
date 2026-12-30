package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;
import android.app.Application;
import android.content.Context;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed entry point.
 *
 * Installed into <b>every</b> process of the target package, not just the main
 * one. Kugou Concept runs a separate player process, and the quality list is
 * built wherever the UI happens to live: hooking only {@code com.kugou.android.lite}
 * left those processes answering the Hi-Res gate for themselves, which is one of
 * the ways the option used to vanish after the app had been in the background.
 *
 * Only the main process runs the daily auto-sign; the other processes get the
 * quality hooks, which are per-process state and must exist in each of them.
 */
public final class MainHook implements IXposedHookLoadPackage {
    static final String TARGET = "com.kugou.android.lite";

    private static volatile boolean mainProcess;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam param) {
        if (!TARGET.equals(param.packageName)) return;
        // ":player", ":push" … all load the same classes and need the same hooks.
        if (param.processName != null && !param.processName.startsWith(TARGET)) return;
        mainProcess = TARGET.equals(param.processName);
        try {
            hookApplicationCreate(param);
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    try {
                        Activity activity = (Activity) hook.thisObject;
                        HiResUnlock.refresh(activity);
                        QualityLock.refresh(activity);
                        if (mainProcess) AutoSignWorker.onActivityResume(activity);
                    } catch (Throwable error) {
                        AutoSignWorker.logError("启动检查", error);
                    }
                }
            });
            XposedBridge.log("KGConceptAutoSign: 已加载 " + param.processName +
                    "，仅支持酷狗概念版 3.4.4（10860）");
        } catch (Throwable error) {
            AutoSignWorker.logError("安装 Hook", error);
        }
    }

    /** Hi-Res flag is read early, so the hook has to exist before the first look. */
    private static void hookApplicationCreate(XC_LoadPackage.LoadPackageParam param) {
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    try {
                        Context context = (Context) hook.thisObject;
                        HiResUnlock.install(context, context.getClassLoader());
                        QualityLock.install(context);
                    } catch (Throwable error) {
                        AutoSignWorker.logError("Hi-Res 初始化", error);
                    }
                }
            });
        } catch (Throwable error) {
            AutoSignWorker.logError("Application Hook", error);
        }
    }
}
