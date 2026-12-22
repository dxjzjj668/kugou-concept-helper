package com.dxjzjj.kgconcept.autosign

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/** Shared settings channel between the module app UI and the hooked process. */
class SettingsProvider : ContentProvider() {
    companion object {
        const val PREFS = "kg_concept_settings"
        @JvmField
        val URI: Uri = Uri.parse("content://com.dxjzjj.kgconcept.autosign.settings")
    }

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val prefs = context!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return when (method) {
            "get" -> Bundle().apply {
                putBoolean("disabled", prefs.getBoolean("disabled", false))
                putBoolean("hires", prefs.getBoolean("hires", false))
                putBoolean("manual", prefs.getBoolean("manual", false))
                putString("result", prefs.getString("result", ""))
                putBoolean("quality_lock", prefs.getBoolean("quality_lock", false))
                putBoolean("quality_auto", prefs.getBoolean("quality_auto", false))
                putInt("quality_target", prefs.getInt("quality_target", 5))
            }
            "set_disabled" -> Bundle().apply {
                prefs.edit().putBoolean("disabled", extras?.getBoolean("disabled") ?: false).apply()
            }
            "set_hires" -> Bundle().apply {
                prefs.edit().putBoolean("hires", extras?.getBoolean("hires") ?: false).apply()
            }
            "set_quality" -> Bundle().apply {
                prefs.edit()
                    .putBoolean("quality_lock", extras?.getBoolean("quality_lock") ?: false)
                    .putBoolean("quality_auto", extras?.getBoolean("quality_auto") ?: false)
                    .putInt("quality_target", extras?.getInt("quality_target", 5) ?: 5)
                    .apply()
            }
            "request_manual" -> Bundle().apply {
                prefs.edit().putBoolean("manual", true).apply()
            }
            "clear_manual" -> Bundle().apply {
                prefs.edit().putBoolean("manual", false).apply()
            }
            "report" -> Bundle().apply {
                prefs.edit().putString("result", extras?.getString("result") ?: "").apply()
            }
            else -> Bundle()
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?): Int = 0
}
