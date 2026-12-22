package com.dxjzjj.kgconcept.autosign;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

/** Reads/writes module settings through the companion app's ContentProvider. */
final class SettingsClient {
    static final Uri URI = Uri.parse("content://com.dxjzjj.kgconcept.autosign.settings");

    private SettingsClient() {}

    static Bundle call(Context context, String method, Bundle extras) {
        try {
            return context.getContentResolver().call(URI, method, null, extras);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Auto sign defaults to enabled when the companion app is missing or broken. */
    static boolean autoEnabled(Context context) {
        Bundle bundle = call(context, "get", null);
        return bundle == null || !bundle.getBoolean("disabled", false);
    }

    static boolean manualRequested(Bundle bundle) {
        return bundle != null && bundle.getBoolean("manual", false);
    }

    static void report(Context context, String text) {
        Bundle extras = new Bundle();
        extras.putString("result", text);
        call(context, "report", extras);
    }
}
