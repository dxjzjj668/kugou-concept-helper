package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;
import android.content.Context;

import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Exposes the host's own Hi-Res quality entry.
 *
 * Kugou 3.4.4 already ships the {@code QUALITY_HIFI_HIGH} tier, the display
 * strings and the official switch method; whether the tier is offered is gated
 * by a grey-release flag read in
 * {@code com.kugou.framework.musicfees.a.b.a()Z}. This hook only answers that
 * local flag with the user's preference so the existing option becomes visible.
 *
 * The real bitrate is still chosen by the server for the signed-in account:
 * a hook cannot and does not grant entitlement, and when the account has no
 * Hi-Res right the server keeps returning the lower quality.
 */
final class HiResUnlock {
    private static final String FLAG_CLASS = "com.kugou.framework.musicfees.a.b";
    private static final String FLAG_METHOD = "a";

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static Context context;
    private static volatile boolean enabled;

    private HiResUnlock() {}

    static void install(Context hostContext, ClassLoader loader) {
        context = hostContext;
        enabled = SettingsStore.read(hostContext).hiresEnabled;
        if (!INSTALLED.compareAndSet(false, true)) return;
        try {
            XposedHelpers.findAndHookMethod(FLAG_CLASS, loader, FLAG_METHOD, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!enabled) return;
                    // Only widen the local display flag; never touch account data.
                    param.setResult(Boolean.TRUE);
                }
            });
            XposedBridge.log("KGConceptAutoSign: Hi-Res 入口开关已挂钩（当前" +
                    (enabled ? "开启" : "关闭") + "）");
        } catch (Throwable error) {
            AutoSignWorker.logError("Hi-Res 挂钩", error);
        }
    }

    /** Re-reads the preference so the switch takes effect without a reboot. */
    static void refresh(Activity activity) {
        if (context == null) return;
        boolean latest = SettingsStore.read(context).hiresEnabled;
        if (latest != enabled) {
            enabled = latest;
            XposedBridge.log("KGConceptAutoSign: Hi-Res 入口开关已" + (latest ? "开启" : "关闭"));
        }
    }
}
