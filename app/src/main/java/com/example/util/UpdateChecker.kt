package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val latestLabel: String,
        val notes: String,
        val releaseUrl: String
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentLabel: String,
        val latestLabel: String,
        val releaseUrl: String
    ) : UpdateCheckResult()

    data class Error(val message: String) : UpdateCheckResult()
}

object UpdateChecker {
    private val SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val VERSION_REGEX = Regex("v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?")

    fun normalizeRepoSlug(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix("/")
            .removeSuffix("/releases")
            .removeSuffix(".git")
        val parts = cleaned.split("/")
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else cleaned
    }

    fun isValidRepoSlug(raw: String): Boolean {
        val slug = normalizeRepoSlug(raw)
        return SLUG_REGEX.matches(slug)
    }

    suspend fun checkGitHubRelease(
        rawSlug: String,
        currentVersionName: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawSlug)
        if (!SLUG_REGEX.matches(slug)) {
            return@withContext UpdateCheckResult.Error(
                "Informe um repositório válido no formato usuario/repositorio."
            )
        }

        val endpoint = "https://api.github.com/repos/$slug/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Pulserecc-Android")
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.Error(
                    "Nenhum lançamento encontrado em $slug. Confira o nome do repositório."
                )
            }
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Error(
                    "Não foi possível consultar agora (HTTP $code)."
                )
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val releaseName = json.optString("name").ifBlank { json.optString("tag_name") }
            val tagName = json.optString("tag_name")
            val releaseNotes = json.optString("body").trim().take(360)
            val rawUrl = json.optString("html_url")
            val safeUrl = if (rawUrl.startsWith("https://github.com/")) {
                rawUrl
            } else {
                "https://github.com/$slug/releases"
            }

            val remoteVer = parseVersion(releaseName) ?: parseVersion(tagName)
            val localVer = parseVersion(currentVersionName)

            if (remoteVer != null && localVer != null && compareVersions(remoteVer, localVer) > 0) {
                UpdateCheckResult.UpdateAvailable(
                    latestLabel = releaseName.ifBlank { tagName },
                    notes = releaseNotes,
                    releaseUrl = safeUrl
                )
            } else {
                UpdateCheckResult.UpToDate(
                    currentLabel = "v$currentVersionName",
                    latestLabel = releaseName.ifBlank { "v$currentVersionName" },
                    releaseUrl = safeUrl
                )
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error(
                "Sem conexão ou falha ao verificar atualizações. Tente novamente."
            )
        } finally {
            connection?.disconnect()
        }
    }

    fun openGitHubReleases(context: Context, rawSlug: String): Boolean {
        val slug = normalizeRepoSlug(rawSlug)
        if (!SLUG_REGEX.matches(slug)) return false
        return openUrl(context, "https://github.com/$slug/releases")
    }

    fun openPlayStore(context: Context) {
        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(marketIntent)
        } catch (_: ActivityNotFoundException) {
            openUrl(context, "https://play.google.com/store/apps/details?id=$pkg")
        }
    }

    fun openUrl(context: Context, url: String): Boolean {
        if (!url.startsWith("https://")) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun parseVersion(raw: String): Triple<Int, Int, Int>? {
        val match = VERSION_REGEX.find(raw) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        return Triple(major, minor, patch)
    }

    private fun compareVersions(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int {
        if (a.first != b.first) return a.first.compareTo(b.first)
        if (a.second != b.second) return a.second.compareTo(b.second)
        return a.third.compareTo(b.third)
    }
}
