package com.dxjzjj.kgconcept.autosign;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Keeps playback quality pinned to the user's choice.
 *
 * Background, reverse-engineered from Kugou 3.4.4 (10860):
 *
 *   com.kugou.android.common.utils.e.c(Context)  picks the quality for a play:
 *       int chosen = e.d();                              // the user's setting
 *       int max    = Integer.parseInt(
 *                        EnvManager.getMaxListenQuality()); // account ceiling
 *       return h.b(chosen <= max ? chosen : max);         // the smaller one
 *
 *   EnvManager.getMaxListenQuality() reads env key 10001 for the current uid,
 *   falling back to useraccount.a.a(). The server rewrites that key after every
 *   account sync, so a freshly-logged-in or downgraded account reports a low
 *   ceiling and the app silently picks a lower quality even though the user
 *   already chose a higher tier.
 *
 * Two independent levers, both local:
 *
 *   LOCK     — force the ceiling to the highest tier, so the clamp stops
 *              lowering what the user picked. Does not grant entitlement: if
 *              the server refuses the higher stream, playback still fails
 *              gracefully and the host falls back on its own.
 *   AUTO     — when the app is about to use something lower than the ceiling,
 *              raise it to the ceiling (the "auto switch to high quality"
 *              behaviour), instead of waiting for the user to fix it by hand.
 *
 * Neither touch the request the player sends to the server, so when the account
 * genuinely lacks a tier the server answer wins and nothing breaks.
 */
final class QualityLock {

    private static final String UTILS = "com.kugou.android.common.utils.e";
    private static final String ENV_MANAGER = "com.kugou.android.app.process.EnvManager";
    private static final String MAX_METHOD = "getMaxListenQuality";

    /**
     * Numeric tiers of com.kugou.common.entity.h, read from its &lt;clinit&gt;:
     *   -1 QUALITY_NONE (".a")
     *    0 流畅   (".b")
     *    1 标准   (".c")
     *    2 高品   (".d")
     *    3 无损   (".e")
     *    5 Hi-Res (".h")   ← 4 is skipped in the host's own numbering
     */
    static final int TIER_HIRES = 5;

    private static volatile boolean installed;
    private static volatile boolean lockEnabled;
    private static volatile boolean autoEnabled;
    private static volatile int targetQuality = TIER_HIRES;

    private QualityLock() {}

    static void install(ClassLoader loader) {
        lockEnabled = false;
        if (installed) return;
        installed = true;
        try {
            hookMaxListenQuality(loader);
            hookQualityPicker(loader);
            XposedBridge.log("KGConceptAutoSign: 音质锁定已安装");
        } catch (Throwable error) {
            AutoSignWorker.logError("音质锁定安装", error);
        }
    }

    /** Applies the user's preference; called on every activity resume. */
    static void refresh(android.content.Context context) {
        SettingsStore.Values values = SettingsStore.read(context);
        lockEnabled = values.qualityLockEnabled;
        autoEnabled = values.qualityAutoEnabled;
        targetQuality = values.qualityTarget;
    }

    /**
     * LOCK: report the account ceiling as the top tier. This is the value the
     * quality picker compares against, so raising it stops the clamp.
     */
    private static void hookMaxListenQuality(ClassLoader loader) {
        XposedHelpers.findAndHookMethod(ENV_MANAGER, loader, MAX_METHOD, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!lockEnabled) return;
                param.setResult(String.valueOf(targetQuality));
            }
        });
    }

    /**
     * AUTO: when the host is about to return a lower tier than the user wants,
     * hand back the wanted tier instead. Returning the same object the host
     * already asked for keeps behaviour identical when nothing needs changing.
     */
    private static void hookQualityPicker(ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(UTILS, loader, "c",
                    android.content.Context.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!autoEnabled) return;
                            Object result = param.getResult();
                            int current = qualityValueOf(result);
                            if (current < 0 || current >= targetQuality) return;
                            param.setResult(qualityOf(targetQuality, result));
                        }
                    });
        } catch (Throwable error) {
            AutoSignWorker.logError("音质自动切换挂钩", error);
        }
    }

    /** Reads com.kugou.common.entity.h.a() → the numeric tier, or -1. */
    private static int qualityValueOf(Object quality) {
        if (quality == null) return -1;
        try {
            Object value = XposedHelpers.callMethod(quality, "a");
            return value instanceof Integer ? (Integer) value : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /**
     * com.kugou.common.entity.h.a(int) → enum instance. Reuses the host's own
     * class so the returned object is the exact type the caller expects.
     */
    private static Object qualityOf(int value, Object sample) {
        if (sample == null) return null;
        try {
            return XposedHelpers.callStaticMethod(sample.getClass(), "a", value);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Exposed for the companion UI so it can show what "top" currently means. */
    static int topQualityValue() {
        return TIER_HIRES;
    }
}
