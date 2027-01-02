package mj.store.ota

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.security.MessageDigest

/** MJ Store OTA: real self-update from Mouade70/mj-store GitHub Releases only. */
data class OtaRelease(
    val version: String,
    val apkUrl: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String?, // from GitHub asset digest "sha256:<hex>", when present
    val notes: String,
    val htmlUrl: String,
)

object MjOta {
    const val REPO = "Mouade70/mj-store"
    const val RELEASES_API = "https://api.github.com/repos/$REPO/releases?per_page=8"
    private const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/"

    /** Numeric dotted compare: 2.10.0 > 2.9.9, suffixes ignored. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+').split('.')
            .map { it.filter(Char::isDigit).toLongOrNull() ?: 0L }
        val pa = parts(a); val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0L }).compareTo(pb.getOrElse(i) { 0L })
            if (d != 0) return d
        }
        return 0
    }

    fun isNewer(currentVersion: String, candidate: String) = compareVersions(candidate, currentVersion) > 0

    /**
     * Newest non-draft release (pre-releases only when [allowPrerelease]) that is newer than
     * [currentVersion] and carries an .apk asset hosted under this repo. Null = up to date.
     */
    /** ABI tags used in split-APK asset names since 5.2.0 (mj-store-<version>-<abi>.apk). */
    private val ABI_TAGS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    fun parseUpdate(
        jsonText: String,
        currentVersion: String,
        allowPrerelease: Boolean = false,
        abis: List<String> = emptyList(),
    ): OtaRelease? {
        val arr = runCatching { Json.parseToJsonElement(jsonText) as? JsonArray }.getOrNull() ?: return null
        var best: OtaRelease? = null
        for (el in arr) {
            val o = el as? JsonObject ?: continue
            fun str(k: String) = (o[k] as? JsonPrimitive)?.content.orEmpty()
            fun bool(k: String) = (o[k] as? JsonPrimitive)?.content == "true"
            if (bool("draft")) continue
            if (bool("prerelease") && !allowPrerelease) continue
            val version = str("tag_name").trim().removePrefix("v").removePrefix("V")
            if (version.isEmpty() || !isNewer(currentVersion, version)) continue
            if (best != null && compareVersions(version, best.version) <= 0) continue
            val assets = o["assets"] as? JsonArray ?: continue
            // Split APKs (5.2.0+): pick the asset for this device's ABI, in the
            // device's own preference order; an untagged (universal) asset is the
            // fallback. With no ABI info (old callers/tests) the first asset wins,
            // as before. A release whose assets are all for other ABIs is skipped:
            // offering it would only fail at install time.
            val candidates = assets.mapNotNull { it as? JsonObject }.filter { ao ->
                val name = (ao["name"] as? JsonPrimitive)?.content.orEmpty()
                val url = (ao["browser_download_url"] as? JsonPrimitive)?.content.orEmpty()
                name.endsWith(".apk", ignoreCase = true) && url.startsWith(DOWNLOAD_PREFIX)
            }
            fun assetName(ao: JsonObject) = (ao["name"] as? JsonPrimitive)?.content.orEmpty().lowercase()
            val chosen = when {
                candidates.isEmpty() -> null
                abis.isEmpty() -> candidates.first()
                else -> abis.firstNotNullOfOrNull { abi ->
                    candidates.firstOrNull { assetName(it).contains(abi.lowercase()) }
                } ?: candidates.firstOrNull { ao -> ABI_TAGS.none { assetName(ao).contains(it) } }
            } ?: continue
            run {
                val ao = chosen
                fun astr(k: String) = (ao[k] as? JsonPrimitive)?.content.orEmpty()
                best = OtaRelease(
                    version = version,
                    apkUrl = astr("browser_download_url"),
                    fileName = "MJStore_$version.apk",
                    sizeBytes = (ao["size"] as? JsonPrimitive)?.longOrNull ?: 0L,
                    sha256 = astr("digest").removePrefix("sha256:").takeIf { it.length == 64 },
                    notes = str("body"),
                    htmlUrl = str("html_url"),
                )
            }
        }
        return best
    }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
