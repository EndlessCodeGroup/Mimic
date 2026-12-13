// Copyright (c) 2026 Osip Fatkullin, EndlessCode Group and contributors
// SPDX-License-Identifier: MIT

package ru.endlesscode.mimic.internal

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration
import java.util.concurrent.CompletableFuture

private const val VERSIONS_URL =
    "https://hangar.papermc.io/api/v1/projects/Mimic/versions?channel=Release&platform=PAPER&limit=25"
private val TIMEOUT = Duration.ofSeconds(5)
private val STABLE_VERSION = Regex("""\d+(\.\d+)*""")

/** Published release with the [summary] taken from the preamble of its release notes. */
internal data class Release(val version: String, val summary: String?) {
    val downloadUrl: String get() = "https://github.com/EndlessCodeGroup/Mimic/releases/tag/v$version"
}

/**
 * Looks for a release newer than [installedVersion] that runs on [minecraftVersion] and logs it, if there is one.
 * Doesn't block the calling thread. The result is `null` if there is no such release or the check failed.
 */
internal fun checkForUpdate(installedVersion: String, minecraftVersion: String): CompletableFuture<Release?> =
    fetchLatestRelease(installedVersion, minecraftVersion)
        .thenApply { latestRelease ->
            latestRelease
                ?.takeIf { isNewerVersion(it.version, installedVersion) }
                ?.also { release ->
                    val lines = listOfNotNull(
                        "Update available: $installedVersion -> ${release.version}",
                        release.summary,
                        "Download: ${release.downloadUrl}",
                    )
                    Log.i(lines.joinToString("\n"))
                }
        }
        .exceptionally { null }

private fun fetchLatestRelease(installedVersion: String, minecraftVersion: String): CompletableFuture<Release?> {
    val request = HttpRequest.newBuilder(URI(VERSIONS_URL))
        .header("User-Agent", "EndlessCodeGroup/Mimic/$installedVersion")
        .timeout(TIMEOUT)
        .build()

    return HttpClient.newHttpClient()
        .sendAsync(request, BodyHandlers.ofString())
        .thenApply { response ->
            check(response.statusCode() == 200) { "HTTP ${response.statusCode()}" }
            parseLatestRelease(response.body(), minecraftVersion)
        }
}

/**
 * Returns the release with the highest stable version listed in the Hangar [response] that runs on [minecraftVersion],
 * or `null` if there is none.
 */
internal fun parseLatestRelease(response: String, minecraftVersion: String): Release? =
    JsonParser.parseString(response).asJsonObject.getAsJsonArray("result")
        .asSequence()
        .map { it.asJsonObject }
        .filter { STABLE_VERSION matches it.versionName }
        .filter { compareVersions(minecraftVersion, lowestMinecraftVersion(it)) >= 0 }
        .maxWithOrNull { first, second -> compareVersions(first.versionName, second.versionName) }
        ?.let { Release(it.versionName, parseSummary(it.get("description")?.asString.orEmpty())) }

private val JsonObject.versionName: String get() = get("name").asString

// Only the lower bound matters: a release is expected to run on Minecraft versions published after it too.
private fun lowestMinecraftVersion(release: JsonObject): String =
    release.getAsJsonObject("platformDependencies").getAsJsonArray("PAPER")
        .map { it.asString }
        .minWith(::compareVersions)

/** Returns the text preceding the first heading or list in [releaseNotes], or `null` if there is none. */
private fun parseSummary(releaseNotes: String): String? =
    releaseNotes.lineSequence()
        .map(String::trim)
        .takeWhile { line -> !line.startsWith("#") && !line.startsWith("- ") && !line.startsWith("* ") }
        .filter(String::isNotEmpty)
        .joinToString("\n")
        .ifEmpty { null }

internal fun isNewerVersion(version: String, installedVersion: String): Boolean =
    compareVersions(version, installedVersion) > 0

/** Compares dot-separated numbers of versions, missing numbers are zeros. */
private fun compareVersions(first: String, second: String): Int {
    val firstNumbers = first.split('.').map(String::toInt)
    val secondNumbers = second.split('.').map(String::toInt)

    return (0 until maxOf(firstNumbers.size, secondNumbers.size))
        .map { firstNumbers.getOrElse(it) { 0 }.compareTo(secondNumbers.getOrElse(it) { 0 }) }
        .firstOrNull { it != 0 } ?: 0
}
