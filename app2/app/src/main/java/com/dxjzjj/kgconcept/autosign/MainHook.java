package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;
import android.app.Application;
import android.content.Context;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** LSPosed entry point. */
public final class MainHook implements IXposedHookLoadPackage {
    static final String TARGET = "com.kugou.android.lite";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam param) {
        if (!TARGET.equals(param.packageName) || !TARGET.equals(param.processName)) return;
        try {
            hookApplicationCreate(param);
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    try {
                        Activity activity = (Activity) hook.thisObject;
                        HiResUnlock.refresh(activity);
                        QualityLock.refresh(activity);
                        AutoSignWorker.onActivityResume(activity);
                    } catch (Throwable error) {
                        AutoSignWorker.logError("启动检查", error);
                    }
                }
            });
            XposedBridge.log("KGConceptAutoSign: 已加载，仅支持酷狗概念版 3.4.4（10860）");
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
                        HiResUnlock.install(context, param.classLoader);
                        QualityLock.install(param.classLoader);
                        QualityLock.refresh(context);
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
