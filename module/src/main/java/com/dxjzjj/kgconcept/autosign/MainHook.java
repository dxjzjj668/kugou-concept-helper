package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;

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
            XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam hook) {
                    try {
                        AutoSignWorker.onActivityResume((Activity) hook.thisObject);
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
}
