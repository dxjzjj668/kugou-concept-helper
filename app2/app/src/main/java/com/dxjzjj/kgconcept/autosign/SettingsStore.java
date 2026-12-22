package com.dxjzjj.kgconcept.autosign;

import android.content.Context;
import android.os.Bundle;

import de.robv.android.xposed.XSharedPreferences;

/**
 * Module settings shared between the companion app and the hooked host process.
 *
 * The host process cannot read the module app's private files directly, so this
 * uses two channels:
 *   1. XSharedPreferences, which LSPosed permits for module preferences;
 *   2. the module app's exported ContentProvider as a fallback.
 * Both read the same `kg_concept_settings` file, so a single write suffices.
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

    private SettingsStore() {}

    /** Snapshot of the current settings; safe defaults when nothing is readable. */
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

    public static Values read(Context context) {
        Values viaPrefs = readXShared();
        if (viaPrefs != null) return viaPrefs;
        Values viaProvider = readProvider(context);
        if (viaProvider != null) return viaProvider;
        return new Values(false, false, false, "", false, false, 5);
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
        try {
            Bundle bundle = context.getContentResolver().call(SettingsClient.URI, "get", null, null);
            if (bundle == null) return null;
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

    public static void clearManual(Context context) {
        try {
            context.getContentResolver().call(SettingsClient.URI, "clear_manual", null, null);
        } catch (Throwable ignored) {
        }
    }
}
