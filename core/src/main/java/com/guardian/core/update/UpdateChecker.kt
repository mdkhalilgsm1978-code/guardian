package com.guardian.core.update

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Latest GitHub Release for Guardian (public repo, no token needed). */
data class UpdateInfo(
    val tag: String, // e.g. "v1.4.0"
    val version: String, // e.g. "1.4.0"
    val apkUrl: String, // Safenest.apk asset, "" if the release has none
    val releaseUrl: String // release page, fallback download route
)

/**
 * In-app update check against the public GitHub Releases API.
 * No token, no account, nothing about the user is sent beyond the
 * request itself. Parsing is deliberately regex-based (no JSON library
 * dependency) and only reads tag_name / html_url / the Safenest.apk
 * asset URL. Failures return a failure Result with a short, user-safe
 * message only — never a raw HTTP code or URL. Rate limits (403/429)
 * fail as [UpdateRateLimitException] so the UI can stay silent.
 */
/** GitHub rate limit (403/429): callers stay silent, never show it. */
class UpdateRateLimitException : IllegalStateException("rate limited")

object UpdateChecker {
    const val LATEST_RELEASE_API =
        "https://api.github.com/repos/mdkhalilgsm1978-code/safenest/releases/latest"
    const val RELEASES_PAGE =
        "https://github.com/mdkhalilgsm1978-code/safenest/releases"

    /** "v1.4.0" / "1.4" -> [1, 4, 0]; non-numeric parts become 0. */
    fun versionParts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.')
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }

    /** True when [latest] is a strictly newer version than [current]. */
    fun isNewer(latest: String, current: String): Boolean {
        val a = versionParts(latest)
        val b = versionParts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Parses the releases/latest JSON body. Null when no tag is present. */
    fun parseLatestRelease(json: String): UpdateInfo? {
        val tag = stringField(json, "tag_name") ?: return null
        val releaseUrl = stringField(json, "html_url") ?: RELEASES_PAGE
        // The signed release asset is exactly "Safenest.apk" (the debug
        // build is "Safenest-debug.apk" and must never be offered).
        var apkUrl = ""
        val nameMatch = Regex("\"name\"\\s*:\\s*\"Safenest\\.apk\"").find(json)
        if (nameMatch != null) {
            val after = json.substring(nameMatch.range.last)
            apkUrl = stringField(after, "browser_download_url") ?: ""
        }
        return UpdateInfo(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            apkUrl = apkUrl,
            releaseUrl = releaseUrl
        )
    }

    private fun stringField(json: String, field: String): String? {
        val match = Regex(
            "\"" + Regex.escape(field) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\""
        ).find(json) ?: return null
        return match.groupValues[1]
            .replace("\\/", "/")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .takeIf { it.isNotBlank() }
    }

    /** Network fetch on IO. Callers cache the result; see preferences. */
    suspend fun fetchLatest(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Safenest-Android")
            }
            val code = connection.responseCode
            if (code == 403 || code == 429) {
                return@withContext Result.failure(UpdateRateLimitException())
            }
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Could not check for updates.")
                )
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val info = parseLatestRelease(body)
                ?: return@withContext Result.failure(
                    IllegalStateException("Could not check for updates.")
                )
            Result.success(info)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Could not check for updates.")
            )
        } finally {
            connection?.disconnect()
        }
    }
}
