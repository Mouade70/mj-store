package mj.store.data

import com.orion.store.data.AppVariant
import com.orion.store.data.VersionOption
import com.orion.store.data.json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder

/**
 * Pure parsers for forge release APIs (GitHub / GitLab / Codeberg-Forgejo), turning a
 * releases JSON body into the same [VersionOption]/[AppVariant] shapes the catalog
 * already renders. No networking here: the caller fetches (with its own auth, cache
 * and rate-limit handling, see [MjForgeReleases.backoffSeconds]) and passes the body in.
 *
 * Why this exists next to the Orion engine's per-app repo detection: these functions
 * are dependency-free and unit-testable, cover GitLab/Codeberg asset shapes the
 * GitHub-shaped code paths do not, and give a single place for the rules that keep a
 * store honest — drafts never surface, pre-releases only on request, only real `.apk`
 * assets become installable variants, and an asset with no recognisable ABI is
 * labelled "Universal" rather than guessed.
 *
 * Rate limits (verified 2027-01-01, subject to change by the hosts):
 * - GitHub REST: 60 requests/hour/IP unauthenticated, 5,000/hour authenticated;
 *   secondary (burst) limits apply too. Honour `x-ratelimit-*` and `Retry-After`.
 * - GitLab.com: instance-configured API limits (self-hosted instances differ);
 *   honour `RateLimit-*` headers and `Retry-After` on 429.
 * - Codeberg (Forgejo): no documented per-token quota headers; be conservative,
 *   cache release lists, and back off on 429. Pagination is `page` + `limit` (max 50).
 *
 * Licensing: release assets belong to each project under its own licence; listing a
 * project's official release APKs does not relicense them. Only ever point these
 * parsers at the project's own repository, never at re-upload mirrors.
 */
enum class MjForge(val displayName: String, val host: String) {
    GITHUB("GitHub", "github.com"),
    GITLAB("GitLab", "gitlab.com"),
    CODEBERG("Codeberg", "codeberg.org"),
}

object MjForgeReleases {

    // ------------------------------------------------------------------ URLs

    /**
     * Releases-list API URL for [owner]/[repo], or null when either segment is not a
     * plausible forge path segment (empty, containing `/`, whitespace, or `..`).
     * For GitLab, [owner] may be a nested group path (`group/subgroup`); it is
     * URL-encoded as one project path, as the GitLab API requires.
     */
    fun releasesApiUrl(forge: MjForge, owner: String, repo: String, perPage: Int = 10): String? {
        val limit = perPage.coerceIn(1, 50)
        return when (forge) {
            MjForge.GITHUB -> {
                if (!validSegment(owner) || !validSegment(repo)) null
                else "https://api.github.com/repos/$owner/$repo/releases?per_page=$limit"
            }
            MjForge.CODEBERG -> {
                if (!validSegment(owner) || !validSegment(repo)) null
                else "https://codeberg.org/api/v1/repos/$owner/$repo/releases?limit=$limit"
            }
            MjForge.GITLAB -> {
                val path = owner.trim('/') + "/" + repo.trim('/')
                if (owner.isBlank() || !validSegment(repo) || path.contains("..") ||
                    path.any { it.isWhitespace() }
                ) null
                else "https://gitlab.com/api/v4/projects/${encode(path)}/releases?per_page=$limit"
            }
        }
    }

    private fun validSegment(s: String): Boolean =
        s.isNotBlank() && s != "." && s != ".." &&
            s.none { it == '/' || it == '\\' || it.isWhitespace() || it == '?' || it == '#' }

    private fun encode(s: String): String =
        URLEncoder.encode(s, Charsets.UTF_8.name()).replace("+", "%20")

    // ------------------------------------------------------------------ parsing

    /**
     * Parses a releases-list body from [forge] into version options, newest first
     * (the order every forge returns), keeping only releases that carry at least one
     * `.apk` asset. Drafts are always dropped; pre-releases (GitHub/Codeberg
     * `prerelease`, GitLab `upcoming_release`) are dropped unless [includePrereleases].
     * A body that is not a JSON array yields an empty list rather than throwing.
     */
    fun parseReleases(
        forge: MjForge,
        jsonText: String,
        includePrereleases: Boolean = false,
    ): List<VersionOption> {
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return root.mapNotNull { parseRelease(forge, it as? JsonObject, includePrereleases) }
    }

    private fun parseRelease(forge: MjForge, rel: JsonObject?, includePrereleases: Boolean): VersionOption? {
        if (rel == null) return null
        if (bool(rel["draft"]) == true) return null
        val prerelease = when (forge) {
            MjForge.GITLAB -> bool(rel["upcoming_release"]) == true
            else -> bool(rel["prerelease"]) == true
        }
        if (prerelease && !includePrereleases) return null

        val tag = str(rel["tag_name"]) ?: return null
        val date = isoDate(str(rel["published_at"]) ?: str(rel["released_at"]) ?: str(rel["created_at"]))
        val variants = assets(forge, rel).mapNotNull { asset ->
            val name = asset.name.substringAfterLast('/')
            if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
            if (!asset.url.startsWith("https://")) return@mapNotNull null
            AppVariant(
                arch = archLabel(name),
                url = asset.url,
                size = asset.size?.takeIf { it > 0 },
                name = name,
                date = date,
            )
        }
        if (variants.isEmpty()) return null
        return VersionOption(
            type = if (prerelease) "Beta" else "Stable",
            version = tag.removePrefix("v").removePrefix("V").ifBlank { tag },
            date = date,
            variants = variants,
            tag = tag,
            notes = (str(rel["body"]) ?: str(rel["description"])).orEmpty().take(MAX_NOTES_CHARS),
        )
    }

    private data class Asset(val name: String, val url: String, val size: Long?)

    private fun assets(forge: MjForge, rel: JsonObject): List<Asset> = when (forge) {
        // GitHub: assets[].{name,browser_download_url,size}
        // Codeberg/Forgejo: same shape, plus download_count.
        MjForge.GITHUB, MjForge.CODEBERG ->
            (rel["assets"] as? JsonArray).orEmpty().mapNotNull { e ->
                val a = e as? JsonObject ?: return@mapNotNull null
                val name = str(a["name"]) ?: return@mapNotNull null
                val url = str(a["browser_download_url"]) ?: return@mapNotNull null
                Asset(name, url, long(a["size"]))
            }
        // GitLab: assets.links[].{name,url,link_type}; no size is reported.
        // Only "package"/"other" links can be APKs; "image"/"runbook" never are.
        MjForge.GITLAB -> {
            val links = ((rel["assets"] as? JsonObject)?.get("links") as? JsonArray).orEmpty()
            links.mapNotNull { e ->
                val a = e as? JsonObject ?: return@mapNotNull null
                val type = str(a["link_type"])?.lowercase()
                if (type != null && type != "package" && type != "other") return@mapNotNull null
                val url = str(a["url"]) ?: return@mapNotNull null
                val name = str(a["name"]) ?: url.substringBefore('?').substringAfterLast('/')
                Asset(name, url, null)
            }
        }
    }

    /** ABI tokens as they appear in real asset names; unknown means Universal, not a guess. */
    fun archLabel(assetName: String): String {
        val n = assetName.lowercase()
        return when {
            "arm64" in n || "aarch64" in n -> "ARMv8a"
            "armeabi" in n || "arm32" in n || "armv7" in n -> "ARMv7a"
            "x86_64" in n || "x64" in n || "amd64" in n -> "x86_64"
            "x86" in n -> "x86"
            else -> "Universal"
        }
    }

    private fun isoDate(raw: String?): String =
        raw?.take(10)?.takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }.orEmpty()

    private const val MAX_NOTES_CHARS = 8_000

    // ------------------------------------------------------------- rate limits

    data class RateLimit(
        val remaining: Long?,
        /** Epoch seconds when the quota resets, when the host reports it. */
        val resetEpochSec: Long?,
        val retryAfterSec: Long?,
    )

    /** Reads GitHub `x-ratelimit-*`, GitLab `RateLimit-*`, and generic `Retry-After`. */
    fun rateLimit(headers: Map<String, String>): RateLimit {
        val h = headers.entries.associate { it.key.lowercase() to it.value.trim() }
        return RateLimit(
            remaining = (h["x-ratelimit-remaining"] ?: h["ratelimit-remaining"])?.toLongOrNull(),
            resetEpochSec = (h["x-ratelimit-reset"] ?: h["ratelimit-reset"])?.toLongOrNull(),
            retryAfterSec = h["retry-after"]?.toLongOrNull(),
        )
    }

    /**
     * Seconds to wait before retrying, or null when no backoff is required.
     * A 403/429 with `Retry-After` waits that long; a 403/429 with an exhausted
     * quota waits until reset; any other 429 waits a conservative minute.
     * Successful responses with quota left never back off.
     */
    fun backoffSeconds(statusCode: Int, headers: Map<String, String>, nowEpochSec: Long): Long? {
        if (statusCode != 403 && statusCode != 429) return null
        val limit = rateLimit(headers)
        limit.retryAfterSec?.takeIf { it > 0 }?.let { return it }
        if (limit.remaining == 0L && limit.resetEpochSec != null) {
            return (limit.resetEpochSec - nowEpochSec).coerceAtLeast(1)
        }
        return if (statusCode == 429) DEFAULT_BACKOFF_SEC else null
    }

    private const val DEFAULT_BACKOFF_SEC = 60L

    // ------------------------------------------------------------------ helpers

    private fun str(e: JsonElement?): String? =
        (e as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun long(e: JsonElement?): Long? =
        (e as? JsonPrimitive)?.longOrNull ?: str(e)?.toLongOrNull()

    private fun bool(e: JsonElement?): Boolean? = (e as? JsonPrimitive)?.booleanOrNull
}
