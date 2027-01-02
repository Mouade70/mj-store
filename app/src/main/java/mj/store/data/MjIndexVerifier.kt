package mj.store.data

import com.orion.store.data.json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.jar.JarFile

/**
 * F-Droid index signature verification (v5.3).
 *
 * Trust chain, exactly as F-Droid clients do it:
 *  1. `entry.jar` is a JAR signed by the repository key. The signer's X.509
 *     certificate SHA-256 must equal the fingerprint pinned in [MjSource]
 *     (taken from each project's own site, never from the repo itself).
 *  2. The signed `entry.json` inside pins `index-v2.json` by SHA-256 + size.
 *  3. The downloaded index bytes must hash to that pin before parsing.
 *
 * Everything fails closed: a missing/unsigned/tampered `entry.jar`, a signer
 * that is not the pinned one, a stale entry, or an index hash mismatch throws
 * [IOException] and the source contributes no apps (its cached apps stay
 * visible via MjExtraApps health handling). There is deliberately no
 * unsigned fallback — TLS to the project domain is not a substitute for the
 * repo signature, because mirrors/CDNs serve these files too.
 */
object MjIndexVerifier {

    /** Parsed, signature-verified `entry.json`. */
    data class Entry(
        val timestampMs: Long,
        /** Days the entry stays valid (`maxAge`); null when the repo omits it. */
        val maxAgeDays: Long?,
        val indexSha256: String,
        val indexSizeBytes: Long,
        val numPackages: Long?,
    )

    private const val MAX_ENTRY_JSON_BYTES = 1024 * 1024
    private const val MAX_JAR_ENTRIES = 64
    /** Clock skew tolerated on the entry timestamp (device clocks drift). */
    private const val FUTURE_SKEW_MS = 24L * 60 * 60 * 1000
    /** Even without `maxAge`, an entry older than this is a replay, not a repo. */
    private const val HARD_MAX_AGE_MS = 90L * 24 * 60 * 60 * 1000

    private val HEX64 = Regex("[0-9a-fA-F]{64}")

    fun isFingerprint(s: String): Boolean = HEX64.matches(s.trim())

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /**
     * Verifies [jarBytes] as a signed `entry.jar` for [source] and returns the
     * verified `entry.json` text. Throws [IOException] on any problem.
     */
    fun verifiedEntryJson(jarBytes: ByteArray, source: MjSource): String {
        val pin = source.fingerprintSha256.trim().uppercase()
        if (!isFingerprint(pin)) {
            throw IOException("${source.name} index: no pinned fingerprint, refusing unverified repo")
        }
        // JarFile verifies manifest digests as entries are read; it needs a file.
        val tmp = File.createTempFile("mj-entry-", ".jar")
        try {
            tmp.writeBytes(jarBytes)
            JarFile(tmp, true).use { jar ->
                val entries = jar.entries().toList()
                if (entries.size > MAX_JAR_ENTRIES) {
                    throw IOException("${source.name} index: entry.jar has ${entries.size} entries")
                }
                // Only entry.json may ride in the signed jar besides META-INF:
                // anything else is a repo we do not understand, fail closed.
                val payload = entries.filter { !it.isDirectory && !it.name.startsWith("META-INF/") }
                if (payload.map { it.name } != listOf("entry.json")) {
                    throw IOException(
                        "${source.name} index: entry.jar payload is ${payload.map { it.name }}, expected [entry.json]",
                    )
                }
                val entry = payload.single()
                if (entry.size > MAX_ENTRY_JSON_BYTES) {
                    throw IOException("${source.name} index: entry.json is ${entry.size} bytes")
                }
                // Reading to EOF is what triggers digest verification;
                // a tampered entry.json throws SecurityException here.
                val bytes = try {
                    jar.getInputStream(entry).use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_ENTRY_JSON_BYTES) {
                                throw IOException("${source.name} index: entry.json over $MAX_ENTRY_JSON_BYTES bytes")
                            }
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                } catch (e: SecurityException) {
                    throw IOException("${source.name} index: entry.jar signature check failed", e)
                }
                // Signer certificates are only populated after the entry was read.
                @Suppress("DEPRECATION")
                val certs = entry.certificates?.toList().orEmpty()
                if (certs.isEmpty()) {
                    throw IOException("${source.name} index: entry.jar is unsigned")
                }
                val signerPins = certs.map { sha256Hex(it.encoded).uppercase() }.toSet()
                if (signerPins != setOf(pin)) {
                    throw IOException(
                        "${source.name} index: signer fingerprint mismatch " +
                            "(pinned ${pin.take(16)}…, got ${signerPins.joinToString { it.take(16) + "…" }})",
                    )
                }
                return bytes.toString(Charsets.UTF_8)
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("${source.name} index: entry.jar unreadable (${e.javaClass.simpleName}: ${e.message})", e)
        } finally {
            tmp.delete()
        }
    }

    /**
     * Parses a verified `entry.json`. Only the plain `index-v2.json` in the
     * repo root is accepted (no diff chain, no path tricks), the pin must be
     * a real SHA-256 + size, and the entry must be fresh: not from the future
     * beyond clock skew, and not older than `maxAge` days (or [HARD_MAX_AGE_MS]
     * when the repo omits `maxAge`).
     */
    fun parseEntry(entryJson: String, source: MjSource, nowMs: Long = System.currentTimeMillis()): Entry {
        val root = runCatching { json.parseToJsonElement(entryJson) as? JsonObject }.getOrNull()
            ?: throw IOException("${source.name} index: entry.json is not JSON")
        fun longOf(o: JsonObject?, k: String): Long? =
            (o?.get(k) as? JsonPrimitive)?.longOrNull
        fun strOf(o: JsonObject?, k: String): String? =
            (o?.get(k) as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }

        val index = root["index"] as? JsonObject
            ?: throw IOException("${source.name} index: entry.json has no index pin")
        val name = strOf(index, "name")
        if (name != "/index-v2.json" && name != "index-v2.json") {
            throw IOException("${source.name} index: entry pins unexpected file '$name'")
        }
        val sha = strOf(index, "sha256")?.lowercase()
        if (sha == null || !HEX64.matches(sha)) {
            throw IOException("${source.name} index: entry index pin is not a SHA-256")
        }
        val size = longOf(index, "size") ?: 0L
        if (size <= 0) throw IOException("${source.name} index: entry index size is $size")

        val timestamp = longOf(root, "timestamp") ?: 0L
        if (timestamp <= 0) throw IOException("${source.name} index: entry has no timestamp")
        if (timestamp > nowMs + FUTURE_SKEW_MS) {
            throw IOException("${source.name} index: entry timestamp is in the future")
        }
        val maxAgeDays = longOf(root, "maxAge")?.takeIf { it > 0 }
        val allowedAge = maxAgeDays?.let { it * 24L * 60 * 60 * 1000 } ?: HARD_MAX_AGE_MS
        if (nowMs - timestamp > allowedAge) {
            throw IOException("${source.name} index: signed entry is stale (maxAge ${maxAgeDays ?: "unset"}d)")
        }
        return Entry(
            timestampMs = timestamp,
            maxAgeDays = maxAgeDays,
            indexSha256 = sha,
            indexSizeBytes = size,
            numPackages = longOf(index, "numPackages"),
        )
    }

    /** The index bytes must be exactly what the signed entry pinned. */
    fun verifyIndexBytes(entry: Entry, indexBytes: ByteArray, source: MjSource) {
        if (indexBytes.size.toLong() != entry.indexSizeBytes) {
            throw IOException(
                "${source.name} index: size ${indexBytes.size} != signed pin ${entry.indexSizeBytes}",
            )
        }
        val actual = sha256Hex(indexBytes)
        if (!actual.equals(entry.indexSha256, ignoreCase = true)) {
            throw IOException("${source.name} index: SHA-256 does not match signed entry pin")
        }
    }

    /** Full chain for tests/callers that already hold both bodies. */
    fun verifiedIndexText(
        entryJarBytes: ByteArray,
        indexBytes: ByteArray,
        source: MjSource,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val entry = parseEntry(verifiedEntryJson(entryJarBytes, source), source, nowMs)
        verifyIndexBytes(entry, indexBytes, source)
        return indexBytes.toString(Charsets.UTF_8)
    }
}
