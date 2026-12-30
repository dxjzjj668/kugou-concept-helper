package com.dxjzjj.kgconcept.autosign.ui

import android.content.Context
import android.content.SharedPreferences
import com.dxjzjj.kgconcept.autosign.VersionCompare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Release check against the public GitHub releases of this module.
 *
 * Read-only, no account, no token: one unauthenticated GET on the "latest
 * release" endpoint plus a version comparison. The request itself is the only
 * thing sent to the network, and nothing is cached on disk except the timestamp
 * of the last check.
 */
object UpdateChecker {

    private const val REPO = "dxjzjj668/kugou-concept-helper"
    private const val ENDPOINT = "https://api.github.com/repos/$REPO/releases/latest"
    private const val RELEASES_PAGE = "https://github.com/$REPO/releases"
    private const val TIMEOUT_MS = 12_000

    /**
     * Outcome of one check.
     *
     * [ok] false means the check itself failed and [message] explains why in one
     * short Chinese sentence; [latestVersion] is null in that case.
     */
    data class Result(
        val ok: Boolean,
        val currentVersion: String,
        val latestVersion: String?,
        val latestTag: String?,
        val notes: String,
        val downloadUrl: String,
        val message: String,
    ) {
        val hasUpdate: Boolean
            get() = ok && latestVersion != null &&
                VersionCompare.isNewer(latestVersion, currentVersion)
    }

    /** Releases page, always valid even when the API call failed. */
    fun releasesUrl(): String = RELEASES_PAGE

    fun downloadUrl(tag: String?): String =
        if (tag.isNullOrBlank()) RELEASES_PAGE else "$RELEASES_PAGE/tag/$tag"

    /** Installed version name, or "" when the package manager cannot answer. */
    fun installedVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (_: Exception) {
        ""
    }

    /**
     * Runs on the IO dispatcher and always returns: a failure is a Result with
     * `ok = false`, never an exception.
     */
    suspend fun check(currentVersion: String): Result = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KGConceptAutoSign")
            }
            val code = connection.responseCode
            if (code != 200) {
                return@withContext failure("服务器返回 $code，请稍后再试", currentVersion)
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name").ifBlank { null }
            val name = json.optString("name").ifBlank { null }
            val notes = json.optString("body").orEmpty()
            // tag_name looks like "v3.1.0"; strip the leading v for comparison.
            val version = (tag ?: name)?.trim()?.trimStart('v', 'V')
            if (version.isNullOrBlank()) {
                return@withContext failure("发布信息里没有版本号", currentVersion)
            }
            Result(
                ok = true,
                currentVersion = currentVersion,
                latestVersion = version,
                latestTag = tag,
                notes = notes,
                downloadUrl = downloadUrl(tag),
                message = "",
            )
        } catch (_: Exception) {
            failure("网络不可用，检查失败", currentVersion)
        } finally {
            connection?.disconnect()
        }
    }

    private fun failure(reason: String, currentVersion: String): Result =
        Result(
            ok = false,
            currentVersion = currentVersion,
            latestVersion = null,
            latestTag = null,
            notes = "",
            downloadUrl = RELEASES_PAGE,
            message = reason,
        )

    /** Delegates to the Java implementation so the same rules are unit-tested. */
    fun compare(a: String, b: String): Int = VersionCompare.compare(a, b)

    // ---- preferences ------------------------------------------------------

    const val KEY_AUTO_CHECK = "update_auto_check"
    const val KEY_LAST_CHECK = "update_last_check_at"
    const val KEY_LAST_VERSION = "update_last_seen_version"

    /** On by default: the check is one small GET, at most once a day. */
    fun autoCheckEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheck(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun lastCheckedAt(prefs: SharedPreferences): Long = prefs.getLong(KEY_LAST_CHECK, 0L)

    fun rememberCheck(prefs: SharedPreferences, version: String?) {
        prefs.edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .putString(KEY_LAST_VERSION, version.orEmpty())
            .apply()
    }

    /** True when the auto check has not run for a day. */
    fun dueForAutoCheck(prefs: SharedPreferences): Boolean =
        System.currentTimeMillis() - lastCheckedAt(prefs) > 24L * 60 * 60 * 1000

    fun formatTime(millis: Long): String {
        if (millis <= 0L) return "尚未检查"
        val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
        return format.format(java.util.Date(millis))
    }
}
