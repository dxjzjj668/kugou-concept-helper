package com.dxjzjj.kgconcept.autosign;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.util.concurrent.atomic.AtomicReference;

import de.robv.android.xposed.XSharedPreferences;

/**
 * Module settings shared between the companion app and the hooked host process.
 *
 * The host process cannot read the module app's private files directly, so there
 * are three channels, tried in this order:
 *
 *   1. XSharedPreferences — a plain file read, no IPC. This is the one that keeps
 *      working when the module app itself has been frozen or killed in the
 *      background, which is exactly the case that used to break the Hi-Res
 *      switch (see read()).
 *   2. The module app's exported ContentProvider — authoritative, but it costs a
 *      binder round trip and needs the module process alive.
 *   3. A mirror of the last successful read, written into the *host's* own private
 *      preferences. It survives the host being killed and restarted, so a found
 *      setting is never forgotten just because both live channels were busy.
 *
 * All three read the same `kg_concept_settings` values, so a single write in the
 * module UI is enough.
 *
 * Every channel can fail transiently: the module app may be frozen by the ROM,
 * the provider may be starting up, or a cold start may race the first resume.
 * read() therefore never reports "everything off" for a failed read — a failure
 * means "no answer", and the last known answer is used instead. Reporting a
 * failure as `false` is what used to make Hi-Res silently switch itself off after
 * the screen had been off for a while.
 */
public final class SettingsStore {
    public static final String PREFS = "kg_concept_settings";
    public static final String PACKAGE = "com.dxjzjj.kgconcept.autosign";

    public static final String KEY_DISABLED = "disabled";
    public static final String KEY_HIRES = "hires";
    public static final String KEY_MANUAL = "manual";
    public static final String KEY_RESULT = "result";
    public static final String KEY_QUALITY_LOCK = "quality_lock";
    public static final String KEY_QUALITY_AUTO = "quality_auto";
    public static final String KEY_QUALITY_TARGET = "quality_target";


    /** Host-side copy of the last successful read; private to whichever app runs this. */
    private static final String MIRROR = "kg_concept_mirror";

    /** Last read that actually reached a live channel, kept for this process. */
    private static final AtomicReference<Values> LAST_GOOD = new AtomicReference<>();

    private SettingsStore() {}

    /** Snapshot of the current settings. */
    public static final class Values {
        public final boolean signDisabled;
        public final boolean hiresEnabled;
        public final boolean manualRequested;
        public final String lastResult;
        /** Pin the account ceiling so the host stops clamping the chosen quality. */
        public final boolean qualityLockEnabled;
        /** Raise a lower quality to the chosen tier automatically. */
        public final boolean qualityAutoEnabled;
        /** Target tier, matching com.kugou.common.entity.h: 0 流畅 … 5 Hi-Res. */
        public final int qualityTarget;

        Values(boolean signDisabled, boolean hiresEnabled, boolean manualRequested, String lastResult,
               boolean qualityLockEnabled, boolean qualityAutoEnabled, int qualityTarget) {
            this.signDisabled = signDisabled;
            this.hiresEnabled = hiresEnabled;
            this.manualRequested = manualRequested;
            this.lastResult = lastResult == null ? "" : lastResult;
            this.qualityLockEnabled = qualityLockEnabled;
            this.qualityAutoEnabled = qualityAutoEnabled;
            this.qualityTarget = qualityTarget;
        }
    }

    /** Used only when nothing was ever read on this device. */
    static Values defaults() {
        return new Values(false, false, false, "", false, false, 5);
    }

    /**
     * Reads the settings without ever inventing a "disabled" answer.
     *
     * Order: live channels → host-side mirror → this process's last good read →
     * defaults. The first three all represent things the user actually chose; only
     * the last one is a fallback for a first run.
     */
    public static Values read(Context context) {
        Values live = readLive(context);
        if (live != null) {
            LAST_GOOD.set(live);
            writeMirror(context, live);
            return live;
        }
        Values mirrored = readMirror(context);
        if (mirrored != null) {
            LAST_GOOD.set(mirrored);
            return mirrored;
        }
        Values known = LAST_GOOD.get();
        if (known != null) return known;
        return defaults();
    }

    /** True when at least one live channel answered just now. */
    static boolean isLive(Context context) {
        return readLive(context) != null;
    }

    private static Values readLive(Context context) {
        Values viaPrefs = readXShared();
        if (viaPrefs != null) return viaPrefs;
        return readProvider(context);
    }

    private static Values readXShared() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(PACKAGE, PREFS);
            prefs.reload();
            if (!prefs.contains(KEY_DISABLED) && !prefs.contains(KEY_HIRES)
                    && !prefs.contains(KEY_MANUAL) && !prefs.contains(KEY_RESULT)) {
                return null;
            }
            return new Values(
                    prefs.getBoolean(KEY_DISABLED, false),
                    prefs.getBoolean(KEY_HIRES, false),
                    prefs.getBoolean(KEY_MANUAL, false),
                    prefs.getString(KEY_RESULT, ""),
                    prefs.getBoolean(KEY_QUALITY_LOCK, false),
                    prefs.getBoolean(KEY_QUALITY_AUTO, false),
                    prefs.getInt(KEY_QUALITY_TARGET, 5));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Values readProvider(Context context) {
        if (context == null) return null;
        try {
            Bundle bundle = context.getContentResolver().call(SettingsClient.URI, "get", null, null);
            if (bundle == null || !bundle.containsKey(KEY_HIRES)) return null;
            return new Values(
                    bundle.getBoolean(KEY_DISABLED, false),
                    bundle.getBoolean(KEY_HIRES, false),
                    bundle.getBoolean(KEY_MANUAL, false),
                    bundle.getString(KEY_RESULT, ""),
                    bundle.getBoolean(KEY_QUALITY_LOCK, false),
                    bundle.getBoolean(KEY_QUALITY_AUTO, false),
                    bundle.getInt(KEY_QUALITY_TARGET, 5));
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Last successful read, kept in the preferences of the process doing the read. */
    private static void writeMirror(Context context, Values values) {
        if (context == null) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences(MIRROR, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit()
                    .putBoolean(KEY_DISABLED, values.signDisabled)
                    .putBoolean(KEY_HIRES, values.hiresEnabled)
                    .putBoolean(KEY_QUALITY_LOCK, values.qualityLockEnabled)
                    .putBoolean(KEY_QUALITY_AUTO, values.qualityAutoEnabled)
                    .putInt(KEY_QUALITY_TARGET, values.qualityTarget);
            editor.apply();
        } catch (Throwable ignored) {
        }
    }

    private static Values readMirror(Context context) {
        if (context == null) return null;
        try {
            SharedPreferences prefs = context.getSharedPreferences(MIRROR, Context.MODE_PRIVATE);
            if (!prefs.contains(KEY_HIRES)) return null;
            return new Values(
                    prefs.getBoolean(KEY_DISABLED, false),
                    prefs.getBoolean(KEY_HIRES, false),
                    false,
                    "",
                    prefs.getBoolean(KEY_QUALITY_LOCK, false),
                    prefs.getBoolean(KEY_QUALITY_AUTO, false),
                    prefs.getInt(KEY_QUALITY_TARGET, 5));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void clearManual(Context context) {
        try {
            context.getContentResolver().call(SettingsClient.URI, "clear_manual", null, null);
        } catch (Throwable ignored) {
        }
    }
}
