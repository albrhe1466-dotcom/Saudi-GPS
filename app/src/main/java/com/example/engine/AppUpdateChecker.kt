package com.example.engine

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val notesAr: String,
    val notesEn: String
)

/**
 * Checks the repository's `version.json` on GitHub so users running an older Saudi GPS APK
 * see a centered Royal Emerald & Gold update dialog linking directly to the latest download page.
 */
object AppUpdateChecker {

    const val VERSION_JSON_URL = "https://raw.githubusercontent.com/albrhe1466-dotcom/Saudi-GPS/main/version.json"
    const val DEFAULT_DOWNLOAD_URL = "https://albrhe1466-dotcom.github.io/Saudi-GPS/"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    fun isUpdateAvailable(
        currentVersionCode: Int,
        currentVersionName: String,
        remoteVersionCode: Int,
        remoteVersionName: String
    ): Boolean {
        if (remoteVersionCode > currentVersionCode) return true
        if (remoteVersionCode < currentVersionCode) return false
        return compareSemver(remoteVersionName, currentVersionName) > 0
    }

    internal fun compareSemver(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.trim().removePrefix("v").split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size, 3)
        for (i in 0 until n) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun parseVersionJson(json: String): AppUpdateInfo? {
        val orgResult = runCatching {
            val obj = JSONObject(json)
            val code = obj.optInt("versionCode", 0)
            val name = obj.optString("versionName").trim()
            if (code <= 0 || name.isBlank()) return@runCatching null
            AppUpdateInfo(
                versionCode = code,
                versionName = name,
                downloadUrl = obj.optString("downloadUrl").ifBlank { DEFAULT_DOWNLOAD_URL },
                notesAr = obj.optString("notesAr").trim(),
                notesEn = obj.optString("notesEn").trim()
            )
        }.getOrNull()
        if (orgResult != null) return orgResult

        // Pure-Kotlin fallback for JVM environments without full org.json implementation
        val code = Regex("\"versionCode\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
        val name = extractJsonString(json, "versionName")?.trim().orEmpty()
        if (code <= 0 || name.isBlank()) return null
        return AppUpdateInfo(
            versionCode = code,
            versionName = name,
            downloadUrl = extractJsonString(json, "downloadUrl")?.takeIf { it.isNotBlank() } ?: DEFAULT_DOWNLOAD_URL,
            notesAr = extractJsonString(json, "notesAr")?.trim().orEmpty(),
            notesEn = extractJsonString(json, "notesEn")?.trim().orEmpty()
        )
    }

    private fun extractJsonString(json: String, key: String): String? {
        val match = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(json) ?: return null
        return match.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\/", "/")
    }

    suspend fun checkForUpdate(
        currentVersionCode: Int,
        currentVersionName: String,
        isOnline: Boolean
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        if (!isOnline) return@withContext null
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return@withContext null
        val req = Request.Builder()
            .url("$VERSION_JSON_URL?t=${System.currentTimeMillis()}")
            .header("User-Agent", "SaudiGPS/$currentVersionName (Android)")
            .header("Cache-Control", "no-cache")
            .build()
        val info = runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                parseVersionJson(body)
            }
        }.getOrNull() ?: return@withContext null

        if (isUpdateAvailable(currentVersionCode, currentVersionName, info.versionCode, info.versionName)) {
            info
        } else {
            null
        }
    }
}
