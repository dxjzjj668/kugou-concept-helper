package com.dxjzjj.kgconcept.autosign;

import android.app.Activity;
import android.content.Context;

import java.lang.reflect.Method;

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
 *
 * Why the option used to disappear after a while in the background
 * ----------------------------------------------------------------
 * The gate is a plain static method, and the host calls it from many places
 * (the quality sheet, the download list, {@code KGMusic.ci()}, …). Three things
 * could leave it answering "false" again while the module switch was still on:
 *
 *   1. The hook was only installed in the main process
 *      ({@code com.kugou.android.lite}), so whenever the UI that builds the
 *      quality list ran in another host process the gate answered for itself.
 *   2. Every {@code Activity.onResume} re-read the preference, and a read that
 *      failed (module app frozen by the ROM, provider still starting up) was
 *      reported as "off" — which latched the switch off until the user opened
 *      the module app again and toggled it.
 *   3. If the class was not yet loaded during {@code Application.onCreate}, the
 *      single install attempt failed silently and was never retried.
 *
 * All three are handled here: install lazily per process and retry, and never
 * turn the flag off because a settings read failed (SettingsStore.read only
 * returns values the user actually chose).
 */
final class HiResUnlock {
    private static final String FLAG_CLASS = "com.kugou.framework.musicfees.a.b";
    private static final String FLAG_METHOD = "a";

    private static volatile boolean hookInstalled;
    private static volatile boolean enabled;
    private static Context context;

    private HiResUnlock() {}

    static void install(Context hostContext, ClassLoader loader) {
        context = hostContext;
        ensureHook(loader);
        reload(hostContext, "启动");
    }

    /**
     * Installs the gate hook once per process. Safe to call repeatedly: it is the
     * only way to recover when the class was not loaded yet at first attempt.
     */
    private static void ensureHook(ClassLoader loader) {
        if (hookInstalled || loader == null) return;
        synchronized (HiResUnlock.class) {
            if (hookInstalled) return;
            Method flag;
            try {
                Class<?> owner = XposedHelpers.findClass(FLAG_CLASS, loader);
                flag = owner.getDeclaredMethod(FLAG_METHOD);
            } catch (Throwable error) {
                // Class not loaded yet in this process; the next resume retries.
                return;
            }
            try {
                XposedBridge.hookMethod(flag, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!enabled) return;
                        // Only widen the local display flag; never touch account data.
                        param.setResult(Boolean.TRUE);
                    }
                });
                hookInstalled = true;
                XposedBridge.log("KGConceptAutoSign: Hi-Res 入口开关已挂钩（当前" +
                        (enabled ? "开启" : "关闭") + "）");
            } catch (Throwable error) {
                AutoSignWorker.logError("Hi-Res 挂钩", error);
            }
        }
    }

    /**
     * Re-reads the preference. Called on every activity resume and when the hook
     * is (re)installed, so the switch still takes effect without a reboot.
     */
    static void refresh(Activity activity) {
        if (activity == null) return;
        if (context == null) context = activity.getApplicationContext();
        ensureHook(activity.getClassLoader());
        reload(context, "刷新");
    }

    private static void reload(Context hostContext, String reason) {
        if (hostContext == null) return;
        boolean latest = SettingsStore.read(hostContext).hiresEnabled;
        if (latest == enabled) return;
        enabled = latest;
        XposedBridge.log("KGConceptAutoSign: Hi-Res 入口开关已" + (latest ? "开启" : "关闭") +
                "（" + reason + "）");
    }

    /** Exposed for the companion UI so it can render the live state. */
    static boolean isEnabled() {
        return enabled;
    }
}
