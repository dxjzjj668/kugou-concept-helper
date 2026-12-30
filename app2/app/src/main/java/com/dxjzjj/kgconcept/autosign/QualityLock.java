package com.dxjzjj.kgconcept.autosign;

import android.content.Context;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Keeps playback on the user's chosen quality without lying to the player.
 *
 * Host behaviour, reverse-engineered from Kugou 3.4.4 (10860):
 *
 *   com.kugou.android.common.utils.e.c(Context)  picks the quality for a play:
 *       int chosen = e.d();                              // the user's setting
 *       int max    = Integer.parseInt(
 *                        EnvManager.getMaxListenQuality()); // server ceiling
 *       return h.b(chosen <= max ? chosen : max);         // the smaller one
 *
 *   EnvManager.getMaxListenQuality() reads env key 0x2711 for the current uid,
 *   falling back to useraccount.a.a().
 *
 * What went wrong in 3.1.0 / 3.2.x (and why it is fixed here)
 * ----------------------------------------------------------
 * The old hooks answered getMaxListenQuality() with the target tier, and rewrote
 * the picker's result upward. Both change only the *numbers* the app reads. The
 * host does not act on those numbers alone: switching tier goes through
 *
 *     PlaybackServiceUtil.setUserSelQuality(String, int, boolean)
 *       → IPC to the playback service → the service re-opens the stream
 *
 * which is what actually tells the player to fetch a different bitrate stream.
 * Editing the getters skipped that step, so the picker claimed Hi-Res while the
 * playback service had never been told: it kept requesting the old stream with
 * the new tier's expectations, the fetch never completed, and playback died with
 * "试听歌曲下载超时，3秒后切换到下一首歌曲". Turning the lock off restored Hi-Res
 * playback immediately, which is the proof it was never an entitlement problem.
 *
 * What this class does instead
 * ----------------------------
 * Nothing is forced. The host picks the tier with its own logic, and afterwards
 * the chosen tier is *reported back* through the host's own official switch, so
 * the playback service is told by the code path that knows how to tell it. When
 * the host already picked what the user wants — the normal case — no call is
 * made at all.
 *
 * The raised tier is per play, never remembered: a song that cannot be served at
 * the target tier costs that one song, and the next song that can be served gets
 * the full tier again. There is no global "downgraded" latch, because the
 * account can play Hi-Res and a single failure says nothing about the next song.
 */
final class QualityLock {

    private static final String UTILS = "com.kugou.android.common.utils.e";
    private static final String UTIL_SERVICE = "com.kugou.framework.service.util.PlaybackServiceUtil";
    private static final String SWITCH_METHOD = "setUserSelQuality";

    /**
     * Numeric tiers of com.kugou.common.entity.h:
     *   -1 QUALITY_NONE, 0 流畅, 1 标准, 2 高品, 3 无损, 5 Hi-Res (4 is skipped).
     */
    static final int TIER_HIRES = QualityLadder.TIER_HIRES;

    private static volatile boolean pickerHooked;
    private static volatile boolean lockEnabled;
    private static volatile boolean autoEnabled;
    private static volatile int targetQuality = TIER_HIRES;

    /** Guards against re-entrancy: our own switch call runs the picker again. */
    private static final AtomicBoolean SWITCHING = new AtomicBoolean();

    /** Last tier we asked the service for, so a repeat is not re-sent. */
    private static volatile int lastRequested = -2;

    private static Context appContext;

    private QualityLock() {}

    static void install(Context context) {
        appContext = context == null ? null : context.getApplicationContext();
        ensureHooks(context == null ? null : context.getClassLoader());
        refresh(context);
    }

    private static void ensureHooks(ClassLoader loader) {
        if (loader == null || pickerHooked) return;
        synchronized (QualityLock.class) {
            if (pickerHooked) return;
            pickerHooked = hookQualityPicker(loader);
        }
    }

    /** Applies the user's preference; called on every activity resume. */
    static void refresh(Context context) {
        if (context == null) return;
        if (appContext == null) appContext = context.getApplicationContext();
        ensureHooks(context.getClassLoader());
        SettingsStore.Values values = SettingsStore.read(context);
        boolean lock = values.qualityLockEnabled;
        boolean auto = values.qualityAutoEnabled;
        int target = values.qualityTarget;
        if (lock == lockEnabled && auto == autoEnabled && target == targetQuality) return;
        lockEnabled = lock;
        autoEnabled = auto;
        targetQuality = target;
        lastRequested = -2;
        XposedBridge.log("KGConceptAutoSign: 音质锁定 " + (lock ? "开" : "关") +
                "，自动抬起 " + (auto ? "开" : "关") + "，目标档 " +
                QualityLadder.label(target));
    }

    /**
     * The only hook: watches what the host decided, and if that is below the
     * user's target, asks the host to switch — through the host's own method.
     *
     * No result is rewritten. The host's decision stands; we only act on it.
     */
    private static boolean hookQualityPicker(ClassLoader loader) {
        try {
            Method picker = XposedHelpers.findClass(UTILS, loader)
                    .getDeclaredMethod("c", Context.class);
            XposedBridge.hookMethod(picker, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!lockEnabled && !autoEnabled) return;
                    if (SWITCHING.get()) return;
                    int decided = qualityValueOf(param.getResult());
                    if (decided < 0 || decided >= targetQuality) {
                        // Host already honours the target: leave it alone.
                        lastRequested = decided;
                        return;
                    }
                    if (decided == lastRequested) return;
                    lastRequested = decided;
                    requestSwitch(param.thisObject, decided);
                }
            });
            return true;
        } catch (Throwable error) {
            AutoSignWorker.logError("音质选择挂钩", error);
            return false;
        }
    }

    /**
     * Asks the host to move to [targetQuality] using its own switch.
     *
     * The signature is setUserSelQuality(String, int, boolean): the first argument
     * names the song and may be null, the third means "user-initiated". Running it
     * from a background thread keeps the IPC off the UI thread; a failure only
     * means this one song plays at the tier the host already chose.
     */
    private static void requestSwitch(Object pickerContext, int decidedTier) {
        final int wanted = targetQuality;
        final String song = null;
        if (!SWITCHING.compareAndSet(false, true)) return;
        try {
            new Thread(() -> {
                try {
                    ClassLoader loader = appContext == null
                            ? QualityLock.class.getClassLoader()
                            : appContext.getClassLoader();
                    XposedHelpers.callStaticMethod(
                            XposedHelpers.findClass(UTIL_SERVICE, loader),
                            SWITCH_METHOD, song, wanted, Boolean.TRUE);
                    XposedBridge.log("KGConceptAutoSign: " +
                            QualityLadder.label(decidedTier) + " → " +
                            QualityLadder.label(wanted) + " 已通过官方切档接口请求");
                } catch (Throwable error) {
                    AutoSignWorker.logError("切换音质", error);
                } finally {
                    SWITCHING.set(false);
                }
            }, "kg-quality-switch").start();
        } catch (Throwable error) {
            SWITCHING.set(false);
            AutoSignWorker.logError("切换音质", error);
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

    /** The tier the user picked, for the companion UI. */
    static int targetTier() {
        return targetQuality;
    }

    /** Exposed for the companion UI so it can show what "top" currently means. */
    static int topQualityValue() {
        return TIER_HIRES;
    }
}
