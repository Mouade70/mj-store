package mj.store.data

import com.orion.store.data.AppItem
import com.orion.store.data.AppVariant
import com.orion.store.data.CatalogProcessor
import com.orion.store.data.IsoTime
import com.orion.store.data.Platform
import com.orion.store.data.VersionOption
import com.orion.store.data.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.GZIPInputStream

/**
 * Extra catalog sources for MJ Store: plain F-Droid-style repositories read through their
 * `index-v2.json`, mapped onto the same [AppItem] the Orion catalog produces.
 *
 * Ids are `source:<sourceId>:<packageName>` (the `shizu:` / `magisk:` pattern), the source's
 * display name rides in [AppItem.tags], and every item arrives fully resolved — icon,
 * screenshots, size and a single Stable [VersionOption] — so no lazy per-app fetch is needed.
 *
 * Since v5.3 every fetch is signature-verified ([MjIndexVerifier]): the signed
 * `entry.jar` must carry the pinned repo fingerprint and the index bytes must
 * match the SHA-256 pin inside it, or the source fails closed.
 *
 * Fetching deliberately uses [HttpURLConnection] instead of the app's OkHttp stack
 * (`com.orion.store.data.Net`): these indexes are one big JSON document per repo
 * (IzzyOnDroid's is ~15 MB), need no cookies/cache/DoH, and keeping this file free of the
 * networking layer makes the parser unit-testable on its own. Timeouts are sized for that
 * 15 MB body on slow mobile data, unlike the catalog client's 8 s call cap.
 */
data class MjSource(
    /** Stable id persisted in settings (`Settings.mjSources`), e.g. `"guardian"`. */
    val id: String,
    /** Display name; also the single entry in each parsed app's [AppItem.tags]. */
    val name: String,
    /** Repository base URL, trailing slash included; `index-v2.json` and every relative
     *  file name in the index (APK, icon, screenshots) resolve against it. */
    val repoUrl: String,
    /** SHA-256 fingerprint of the repo signing certificate, from the project's
     *  own site. Empty = unverifiable, and [MjIndexVerifier] refuses the repo. */
    val fingerprintSha256: String = "",
) {
    val indexUrl: String get() = repoUrl.trimEnd('/') + "/index-v2.json"
    val entryJarUrl: String get() = repoUrl.trimEnd('/') + "/entry.jar"
}

object MjSources {
    // Fingerprints from each project's own repo page (guardianproject.info/fdroid,
    // microg.org/fdroid, apt.izzysoft.de/fdroid/index/info), re-checked 2027-01-02.
    val GUARDIAN = MjSource(
        "guardian", "Guardian Project", "https://guardianproject.info/fdroid/repo/",
        "B7C2EEFD8DAC7806AF67DFCD92EB18126BC08312A7F2D6F3862E46013C7A6135",
    )
    val MICROG = MjSource(
        "microg", "microG", "https://microg.org/fdroid/repo/",
        "9BD06727E62796C0130EB6DAB39B73157451582CBD138E86C468ACC395D14165",
    )
    /** ~1,400 packages behind a ~15 MB index: opt-in, never part of the default set. */
    val IZZY = MjSource(
        "izzy", "IzzyOnDroid", "https://apt.izzysoft.de/fdroid/repo/",
        "3BF0D6ABFEAE2F401707B6D966BE743BF0EEE49C2561B9BA39073711F628937A",
    )

    val ALL: List<MjSource> = listOf(GUARDIAN, MICROG, IZZY)

    fun byId(id: String): MjSource? = ALL.firstOrNull { it.id == id }

    // ------------------------------------------------------------------ parsing

    /**
     * Parses one repo's `index-v2.json` body into apps, sorted by name.
     *
     * Per package: name/summary/description prefer `en-US`, then any `en-*`, then any locale;
     * icon/screenshot/APK names are resolved against [MjSource.repoUrl]. Packages with no
     * usable APK build are skipped, and a body that is not an index at all yields an empty
     * list rather than throwing.
     *
     * Build selection is ABI-aware (v5.3, for per-ABI split repos like KDE/SimpleX):
     * builds whose `nativecode` does not intersect [abis] (device preference order,
     * e.g. `Build.SUPPORTED_ABIS`) are never offered — an arm64-only build on an
     * armeabi-v7a phone only fails at install time — and builds needing a newer
     * Android than [sdkInt] are skipped too. Among compatible builds the newest
     * versionName wins first (split versionCodes differ by an ABI offset, so raw
     * versionCode must not let an older release's arm64 split beat a newer
     * release), then the highest versionCode, then `added`. Every compatible
     * build of the chosen versionName is exposed as a variant, best first.
     * Empty [abis] / zero [sdkInt] mean "unknown" (legacy callers, tests): no
     * filtering, previous highest-versionCode behaviour within the newest name.
     */
    fun parseIndex(
        jsonText: String,
        source: MjSource,
        abis: List<String> = emptyList(),
        sdkInt: Int = 0,
    ): List<AppItem> {
        val root = runCatching { json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return emptyList()
        val packages = root["packages"] as? JsonObject ?: return emptyList()
        return packages.entries.mapNotNull { (pkg, entry) ->
            parsePackage(pkg, entry as? JsonObject, source, abis, sdkInt)
        }.sortedBy { it.name.lowercase() }
    }

    private fun parsePackage(
        pkg: String,
        entry: JsonObject?,
        source: MjSource,
        abis: List<String>,
        sdkInt: Int,
    ): AppItem? {
        if (pkg.isBlank() || entry == null) return null
        val meta = entry["metadata"] as? JsonObject ?: JsonObject(emptyMap())
        val builds = selectBuilds(entry["versions"], abis, sdkInt)
        val build = builds.firstOrNull() ?: return null

        val name = localized(meta["name"]) ?: pkg
        val summary = localized(meta["summary"])?.let(::cleanText)
        val description = localized(meta["description"])?.let(::cleanText)
        val body = when {
            summary.isNullOrBlank() -> description.orEmpty()
            description.isNullOrBlank() -> summary
            description.startsWith(summary) -> description
            else -> "$summary\n\n$description"
        }
        fun variantOf(b: Build): AppVariant {
            val date = b.addedMs.takeIf { it > 0 }?.let { IsoTime.isoDateFromEpochSeconds(it / 1000) }.orEmpty()
            return AppVariant(
                arch = archLabel(b.nativeCode),
                url = resolve(source, b.fileName),
                size = b.sizeBytes,
                name = b.fileName.substringAfterLast('/'),
                date = date,
            )
        }
        val variants = builds.map(::variantOf)
        val variant = variants.first()
        val downloadUrl = variant.url
        val date = variant.date
        return AppItem(
            id = "source:${source.id}:$pkg",
            name = name,
            description = body,
            icon = localizedFile(meta["icon"])?.let { resolve(source, it) }.orEmpty(),
            version = build.versionName,
            latestVersion = build.versionName,
            downloadUrl = downloadUrl,
            variants = variants,
            availableVersions = listOf(
                VersionOption(
                    type = "Stable",
                    version = build.versionName,
                    date = date,
                    variants = variants,
                    versionCode = build.versionCode,
                )
            ),
            repoUrl = str(meta["sourceCode"])?.let(::httpsUrlOrNull),
            packageName = pkg,
            category = firstCategory(meta["categories"]) ?: "Utility",
            tags = listOf(source.name),
            platform = Platform.ANDROID,
            size = CatalogProcessor.formatSize(build.sizeBytes),
            author = authorName(meta) ?: "Unknown",
            screenshots = screenshots(meta["screenshots"]).map { resolve(source, it) },
            officialSite = str(meta["webSite"])?.let(::httpsUrlOrNull),
            releaseNotes = localized(meta["changelog"])?.let(::httpsUrlOrNull),
        )
    }

    private data class Build(
        val versionName: String,
        val versionCode: Long,
        val fileName: String,
        val sizeBytes: Long?,
        val addedMs: Long,
        val nativeCode: List<String>,
        val minSdk: Long = 0,
    )

    /**
     * Compatible builds of the newest versionName, best first (see [parseIndex]).
     * Empty when nothing installable exists for this device.
     */
    private fun selectBuilds(versions: JsonElement?, abis: List<String>, sdkInt: Int): List<Build> {
        val entries: List<JsonObject> = when (versions) {
            is JsonObject -> versions.values.mapNotNull { it as? JsonObject }
            is JsonArray -> versions.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }
        val all = entries.mapNotNull { v ->
            val file = v["file"] as? JsonObject
            val fileName = str(file?.get("name"))?.takeIf { it.endsWith(".apk", ignoreCase = true) } ?: return@mapNotNull null
            val manifest = v["manifest"] as? JsonObject
            val code = long(manifest?.get("versionCode")) ?: long(v["versionCode"]) ?: return@mapNotNull null
            val usesSdk = manifest?.get("usesSdk") as? JsonObject
            Build(
                versionName = str(manifest?.get("versionName")) ?: str(v["versionName"]) ?: code.toString(),
                versionCode = code,
                fileName = fileName,
                sizeBytes = long(file?.get("size"))?.takeIf { it > 0 },
                addedMs = epochMs(long(v["added"])),
                nativeCode = (manifest?.get("nativecode") as? JsonArray).orEmpty()
                    .mapNotNull { str(it) },
                minSdk = long(usesSdk?.get("minSdkVersion")) ?: long(manifest?.get("minSdkVersion")) ?: 0L,
            )
        }
        val compatible = all.filter { b ->
            (sdkInt <= 0 || b.minSdk <= sdkInt) && isAbiCompatible(b.nativeCode, abis)
        }
        if (compatible.isEmpty()) return emptyList()
        val newestName = compatible.maxWithOrNull { a, b ->
            val byName = versionNameKey(a.versionName).compareTo(versionNameKey(b.versionName))
            if (byName != 0) byName else a.addedMs.compareTo(b.addedMs)
        }!!.versionName
        return compatible.filter { it.versionName == newestName }
            .sortedWith(
                compareByDescending<Build> { abiPreference(it.nativeCode, abis) }
                    .thenByDescending { it.versionCode }
                    .thenByDescending { it.addedMs },
            )
            .distinctBy { it.fileName }
    }

    /** No native code = universal. `armeabi` builds run on armeabi-v7a devices. */
    private fun isAbiCompatible(nativeCode: List<String>, abis: List<String>): Boolean {
        if (abis.isEmpty() || nativeCode.isEmpty()) return true
        val device = abis.map { it.lowercase() }.toSet()
        return nativeCode.any { code ->
            val c = code.lowercase()
            c in device || (c == "armeabi" && "armeabi-v7a" in device)
        }
    }

    /**
     * Higher is better: a build for the device's first ABI beats one for its
     * second, which beats universal. Split versionCodes already encode this
     * order in practice; this keeps it true even when they do not.
     */
    private fun abiPreference(nativeCode: List<String>, abis: List<String>): Int {
        if (abis.isEmpty()) return 0
        if (nativeCode.isEmpty()) return 0
        val codes = nativeCode.map { it.lowercase() }.toSet()
        val idx = abis.indexOfFirst { abi ->
            val a = abi.lowercase()
            a in codes || (a == "armeabi-v7a" && "armeabi" in codes)
        }
        return if (idx < 0) -1 else abis.size - idx
    }

    /** Numeric dotted key: "24.12" > "24.8", "2.0" > "1.9.9"; suffixes ignored. */
    private fun versionNameKey(name: String): List<Long> =
        name.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+').substringBefore(' ')
            .split('.').map { part -> part.filter(Char::isDigit).toLongOrNull() ?: 0L }

    private operator fun List<Long>.compareTo(other: List<Long>): Int {
        for (i in 0 until maxOf(size, other.size)) {
            val d = getOrElse(i) { 0L }.compareTo(other.getOrElse(i) { 0L })
            if (d != 0) return d
        }
        return 0
    }

    /** Index v2 timestamps are epoch milliseconds; tolerate seconds from hand-rolled repos. */
    private fun epochMs(raw: Long?): Long = when {
        raw == null || raw <= 0 -> 0L
        raw < 100_000_000_000L -> raw * 1000L
        else -> raw
    }

    private fun archLabel(nativeCode: List<String>): String {
        if (nativeCode.isEmpty()) return "Universal"
        val labels = nativeCode.map {
            when (it.lowercase()) {
                "arm64-v8a" -> "ARMv8a"
                "armeabi-v7a", "armeabi" -> "ARMv7a"
                else -> it
            }
        }.distinct()
        return if (labels.size >= 3) "Universal" else labels.joinToString(" / ")
    }

    // ------------------------------------------------------------- field helpers

    private fun str(e: JsonElement?): String? =
        (e as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun long(e: JsonElement?): Long? =
        (e as? JsonPrimitive)?.longOrNull ?: str(e)?.toLongOrNull()

    /** Locale keys in preference order: exact en-US, then any en-*, then the rest alphabetically. */
    private fun localeOrder(keys: Set<String>): List<String> =
        keys.sortedWith(compareBy({ when {
            it.equals("en-US", ignoreCase = true) -> 0
            it.startsWith("en", ignoreCase = true) -> 1
            else -> 2
        } }, { it.lowercase() }))

    /** A localized string map (`{"en-US": "...", "de": "..."}`) or a plain string. */
    private fun localized(e: JsonElement?): String? = when (e) {
        is JsonPrimitive -> str(e)
        is JsonObject -> localeOrder(e.keys).firstNotNullOfOrNull { str(e[it]) }
        else -> null
    }

    /** A localized file map (`{"en-US": {"name": "pkg/en-US/icon.png", ...}}`), or a plain name. */
    private fun localizedFile(e: JsonElement?): String? = when (e) {
        is JsonPrimitive -> str(e)
        is JsonObject -> localeOrder(e.keys).firstNotNullOfOrNull { key ->
            when (val v = e[key]) {
                is JsonPrimitive -> str(v)
                is JsonObject -> str(v["name"])
                else -> null
            }
        }
        else -> null
    }

    /** `{"phone": {"en-US": [{"name": "..."}]}, "sevenInch": {...}}`, phone first, capped. */
    private fun screenshots(e: JsonElement?): List<String> {
        val byType = e as? JsonObject ?: return emptyList()
        val typeOrder = listOf("phone", "sevenInch", "tenInch", "tv", "wear")
        val types = typeOrder.filter { it in byType } + byType.keys.filter { it !in typeOrder }.sorted()
        val out = mutableListOf<String>()
        for (type in types) {
            val byLocale = byType[type] as? JsonObject ?: continue
            val shots = localeOrder(byLocale.keys).firstNotNullOfOrNull { key ->
                (byLocale[key] as? JsonArray)?.mapNotNull { shot ->
                    when (shot) {
                        is JsonPrimitive -> str(shot)
                        is JsonObject -> str(shot["name"])
                        else -> null
                    }
                }?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            out += shots
            if (out.size >= 10) break
        }
        return out.distinct().take(10)
    }

    private fun firstCategory(e: JsonElement?): String? = when (e) {
        is JsonArray -> e.firstNotNullOfOrNull { str(it) }
        is JsonObject -> e.keys.firstOrNull()?.takeIf { it.isNotBlank() }
        else -> str(e)
    }

    private fun authorName(meta: JsonObject): String? = when (val author = meta["author"]) {
        is JsonObject -> str(author["name"])
        else -> str(author) ?: str(meta["authorName"])
    }

    /**
     * Index file names are repo-relative even when they start with `/`
     * (`/org.example_12.apk` lives under the repo base, not the host root).
     *
     * HTTPS-only: an absolute `https://` name is kept, `http://` is upgraded, and
     * every other scheme (`file:`, `data:`, `javascript:`, …) or protocol-relative
     * `//host/…` name is demoted to a repo-relative path — a hostile or sloppy
     * index can never make MJ Store fetch an APK/icon over cleartext or off-repo
     * through a scheme the downloader would honour.
     */
    private fun resolve(source: MjSource, name: String): String {
        val n = name.trim()
        return when {
            n.startsWith("https://", ignoreCase = true) -> "https://" + n.substring(8)
            n.startsWith("http://", ignoreCase = true) -> "https://" + n.substring(7)
            else -> source.repoUrl.trimEnd('/') + "/" +
                n.replace('\\', '/').trimStart('/')
                    .replace(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:"), "")
                    .trimStart('/')
        }
    }

    /** Metadata links (source code, website, changelog): HTTPS only, `http://` upgraded, anything else dropped. */
    private fun httpsUrlOrNull(raw: String): String? {
        val n = raw.trim()
        return when {
            n.startsWith("https://", ignoreCase = true) -> "https://" + n.substring(8)
            n.startsWith("http://", ignoreCase = true) -> "https://" + n.substring(7)
            else -> null
        }
    }

    /** F-Droid descriptions carry light HTML/markdown; the detail screen renders plain text. */
    private fun cleanText(raw: String): String = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>"), "\n\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
        .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    // ------------------------------------------------------------------ dedupe

    /**
     * Drops incoming apps whose package already exists in [existing] (the main catalog wins)
     * or earlier in [incoming] itself (earlier sources win). Package-less items dedupe by id.
     */
    fun dedupe(incoming: List<AppItem>, existing: Collection<AppItem> = emptyList()): List<AppItem> {
        val seenPackages = existing.mapNotNull { it.packageName?.lowercase()?.takeIf(String::isNotBlank) }.toMutableSet()
        val seenIds = existing.map { it.id }.toMutableSet()
        return incoming.filter { app ->
            val pkg = app.packageName?.lowercase()?.takeIf(String::isNotBlank)
            when {
                pkg != null -> seenPackages.add(pkg)
                app.id.isNotBlank() -> seenIds.add(app.id)
                else -> true
            }
        }
    }

    /** [existing] with the non-duplicate [incoming] apps appended. */
    fun merge(existing: List<AppItem>, incoming: List<AppItem>): List<AppItem> =
        existing + dedupe(incoming, existing)

    // ------------------------------------------------------------------ fetching

    /**
     * Downloads, signature-verifies and parses one source's index (v5.3):
     * signed `entry.jar` against the pinned fingerprint, then `index-v2.json`
     * against the SHA-256/size pin inside it ([MjIndexVerifier]). Any failure
     * — non-200, timeout, oversize, bad signature, stale entry, hash mismatch
     * — throws [IOException]; there is no unverified fallback. [abis]/[sdkInt]
     * are the device's, for ABI-aware build selection in [parseIndex].
     */
    suspend fun fetch(
        source: MjSource,
        abis: List<String> = emptyList(),
        sdkInt: Int = 0,
    ): List<AppItem> = withContext(Dispatchers.IO) {
        parseIndex(downloadVerifiedIndex(source), source, abis, sdkInt)
    }

    /** The verified index body; internal so tests can drive it with a local server. */
    internal fun downloadVerifiedIndex(source: MjSource): String {
        val entryJson = MjIndexVerifier.verifiedEntryJson(
            downloadBytes(source, source.entryJarUrl, MAX_ENTRY_JAR_BYTES, "application/java-archive"),
            source,
        )
        val entry = MjIndexVerifier.parseEntry(entryJson, source)
        if (entry.indexSizeBytes > MAX_INDEX_BYTES) {
            throw IOException("${source.name} index: signed size ${entry.indexSizeBytes} over cap $MAX_INDEX_BYTES")
        }
        val indexBytes = downloadBytes(source, source.indexUrl, entry.indexSizeBytes, "application/json")
        MjIndexVerifier.verifyIndexBytes(entry, indexBytes, source)
        return indexBytes.toString(Charsets.UTF_8)
    }

    /**
     * Fetches every enabled source in parallel and returns their apps deduped against
     * [existing] and each other, in [ALL] order. One failing source never sinks the rest:
     * its apps are simply absent, so callers can treat an empty result as "keep the catalog".
     */
    suspend fun fetchEnabled(
        enabledIds: Set<String>,
        existing: Collection<AppItem> = emptyList(),
        abis: List<String> = emptyList(),
        sdkInt: Int = 0,
    ): List<AppItem> = coroutineScope {
        val sources = ALL.filter { it.id in enabledIds }
        val results = sources.map { source ->
            async { runCatching { fetch(source, abis, sdkInt) }.getOrDefault(emptyList()) }
        }.awaitAll()
        dedupe(results.flatten(), existing)
    }

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000
    /** IzzyOnDroid's index is ~15 MB today; this only guards against a runaway body. */
    private const val MAX_INDEX_BYTES = 96L * 1024 * 1024
    /** entry.jar is a few KB; anything near this is not an entry point. */
    private const val MAX_ENTRY_JAR_BYTES = 2L * 1024 * 1024

    private fun downloadBytes(source: MjSource, url: String, maxBytes: Long, accept: String): ByteArray {
        // HTTPS-only, and HttpURLConnection does not follow https→http redirects,
        // so a downgrade redirect surfaces as a non-200 failure below, never cleartext.
        // The final URL is re-checked anyway: signature/hash pins protect content,
        // but there is no reason to ever speak cleartext to a repo.
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw IOException("${source.name} index: refusing non-HTTPS repo URL")
        }
        val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", accept)
            setRequestProperty("Accept-Encoding", "gzip")
            setRequestProperty("User-Agent", "MJ Store (Android; F-Droid index client)")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("${source.name} index: HTTP $code")
            if (!conn.url.protocol.equals("https", ignoreCase = true)) {
                throw IOException("${source.name} index: redirect downgraded to ${conn.url.protocol}")
            }
            val raw = conn.inputStream
            val stream = if (conn.contentEncoding?.contains("gzip", ignoreCase = true) == true) {
                GZIPInputStream(raw)
            } else raw
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw IOException("${source.name} index: over $maxBytes bytes")
                    out.write(buffer, 0, read)
                }
                return out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}
