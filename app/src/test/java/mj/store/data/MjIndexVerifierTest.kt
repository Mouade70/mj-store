package mj.store.data

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoGeneratorBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * F-Droid entry.jar verification against a JAR signed in-test with a fresh
 * key (BouncyCastle is already an app dependency): correct pin passes,
 * wrong pin / unsigned / tampered / stale all fail closed.
 */
class MjIndexVerifierTest {

    private val indexBytes = """{"packages":{}}""".toByteArray()
    private val now = 1_798_878_363_729L // entry timestamp + 0; tests move `now`, not the fixture

    private fun entryJson(
        sha: String = MjIndexVerifier.sha256Hex(indexBytes),
        size: Long = indexBytes.size.toLong(),
        timestamp: Long = now,
        maxAge: Long? = 14,
        name: String = "/index-v2.json",
    ): String {
        val maxAgePart = if (maxAge == null) "" else ""","maxAge":$maxAge"""
        return """{"timestamp":$timestamp,"version":30000$maxAgePart,""" +
            """"index":{"name":"$name","sha256":"$sha","size":$size,"numPackages":0},"diffs":{}}"""
    }

    // ------------------------------------------------------------ signed jar

    private class TestRepo(val jarBytes: ByteArray, val fingerprint: String)

    private fun signedEntryJar(entryJson: String): TestRepo {
        val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=MJ Store Test Repo")
        val cert: X509Certificate = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(
                name, BigInteger.ONE, Date(now - 86_400_000), Date(now + 365L * 86_400_000),
                name, keyPair.public,
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)),
        )
        fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(bytes),
        )
        val entryBytes = entryJson.toByteArray()
        val section = "Name: entry.json\r\nSHA-256-Digest: ${b64(entryBytes)}\r\n\r\n"
        val manifest = "Manifest-Version: 1.0\r\nCreated-By: MJ Store tests\r\n\r\n$section"
        val sf = "Signature-Version: 1.0\r\nCreated-By: MJ Store tests\r\n" +
            "SHA-256-Digest-Manifest: ${b64(manifest.toByteArray())}\r\n\r\n" +
            "Name: entry.json\r\nSHA-256-Digest: ${b64(section.toByteArray())}\r\n\r\n"
        val generator = CMSSignedDataGenerator().apply {
            addSignerInfoGenerator(
                JcaSimpleSignerInfoGeneratorBuilder()
                    .setProvider("BC")
                    .build("SHA256withRSA", keyPair.private, cert),
            )
            addCertificates(JcaCertStore(listOf(cert)))
        }
        val pkcs7 = generator.generate(CMSProcessableByteArray(sf.toByteArray()), true).encoded

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            put("META-INF/MANIFEST.MF", manifest.toByteArray())
            put("META-INF/REPO.SF", sf.toByteArray())
            put("META-INF/REPO.RSA", pkcs7)
            put("entry.json", entryBytes)
        }
        return TestRepo(out.toByteArray(), MjIndexVerifier.sha256Hex(cert.encoded).uppercase())
    }

    private fun source(fingerprint: String) =
        MjSource("test", "Test Repo", "https://example.org/fdroid/repo/", fingerprint)

    private fun assertRefused(block: () -> Unit) {
        try {
            block()
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().isNotBlank())
        }
    }

    init {
        if (java.security.Security.getProvider("BC") == null) {
            java.security.Security.addProvider(org.bouncycastle.jce.provider.BouncyCastleProvider())
        }
    }

    // ---------------------------------------------------------------- tests

    @Test fun signedEntryAndPinnedIndexVerify() {
        val repo = signedEntryJar(entryJson())
        val text = MjIndexVerifier.verifiedIndexText(
            repo.jarBytes, indexBytes, source(repo.fingerprint), nowMs = now,
        )
        assertEquals(String(indexBytes), text)
    }

    @Test fun wrongFingerprintIsRefused() {
        val repo = signedEntryJar(entryJson())
        assertRefused {
            MjIndexVerifier.verifiedEntryJson(repo.jarBytes, source("0".repeat(64)))
        }
    }

    @Test fun missingPinIsRefused() {
        val repo = signedEntryJar(entryJson())
        assertRefused { MjIndexVerifier.verifiedEntryJson(repo.jarBytes, source("")) }
        assertRefused { MjIndexVerifier.verifiedEntryJson(repo.jarBytes, source("not-hex")) }
    }

    @Test fun unsignedJarIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("entry.json"))
            zip.write(entryJson().toByteArray()); zip.closeEntry()
        }
        val repo = signedEntryJar(entryJson())
        assertRefused {
            MjIndexVerifier.verifiedEntryJson(out.toByteArray(), source(repo.fingerprint))
        }
    }

    @Test fun tamperedEntryJsonIsRefused() {
        val repo = signedEntryJar(entryJson())
        // Rebuild the zip with a different entry.json, keeping the signature files:
        // the manifest digest no longer matches, JarFile must throw.
        val tampered = entryJson(sha = "a".repeat(64), size = 999)
        val entries = mutableListOf<Pair<String, ByteArray>>()
        java.util.zip.ZipInputStream(repo.jarBytes.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entries += e.name to zip.readBytes()
            }
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(if (name == "entry.json") tampered.toByteArray() else bytes)
                zip.closeEntry()
            }
        }
        assertRefused {
            MjIndexVerifier.verifiedEntryJson(out.toByteArray(), source(repo.fingerprint))
        }
    }

    @Test fun indexHashOrSizeMismatchIsRefused() {
        val repo = signedEntryJar(entryJson())
        val src = source(repo.fingerprint)
        assertRefused {
            MjIndexVerifier.verifiedIndexText(repo.jarBytes, """{"packages":{"x":{}}}""".toByteArray(), src, now)
        }
        // Same length, different bytes: size passes, hash must catch it.
        assertRefused {
            MjIndexVerifier.verifiedIndexText(repo.jarBytes, """{"packages":[]}""".toByteArray(), src, now)
        }
    }

    @Test fun staleOrFutureEntryIsRefused() {
        val src = source("a".repeat(64))
        val day = 86_400_000L
        // maxAge 14d: 15 days later is a replay.
        assertRefused { MjIndexVerifier.parseEntry(entryJson(), src, nowMs = now + 15 * day) }
        // No maxAge: hard cap still applies.
        assertRefused {
            MjIndexVerifier.parseEntry(entryJson(maxAge = null), src, nowMs = now + 91 * day)
        }
        // Timestamp two days in the future (beyond clock-skew tolerance).
        assertRefused { MjIndexVerifier.parseEntry(entryJson(), src, nowMs = now - 2 * day) }
        // Fresh enough passes.
        val entry = MjIndexVerifier.parseEntry(entryJson(), src, nowMs = now + 13 * day)
        assertEquals(14L, entry.maxAgeDays)
        assertEquals(indexBytes.size.toLong(), entry.indexSizeBytes)
    }

    @Test fun entryPinningAnotherFileIsRefused() {
        val src = source("a".repeat(64))
        assertRefused {
            MjIndexVerifier.parseEntry(entryJson(name = "/diff/123.json"), src, nowMs = now)
        }
        assertRefused {
            MjIndexVerifier.parseEntry(entryJson(name = "../index-v2.json"), src, nowMs = now)
        }
        assertRefused {
            MjIndexVerifier.parseEntry(entryJson(sha = "xyz"), src, nowMs = now)
        }
        assertRefused { MjIndexVerifier.parseEntry("not json", src, nowMs = now) }
    }

    @Test fun everyKnownSourceHasAPinnedFingerprint() {
        val all = MjSources.ALL + MjExtraSources.ALL.map { it.source }
        assertEquals(10, all.size)
        for (s in all) {
            assertTrue("${s.id} fingerprint", MjIndexVerifier.isFingerprint(s.fingerprintSha256))
            assertTrue(s.entryJarUrl.endsWith("/entry.jar"))
        }
        // No two repos share a signing key pin by accident.
        assertEquals(all.size, all.map { it.fingerprintSha256 }.distinct().size)
    }
}
