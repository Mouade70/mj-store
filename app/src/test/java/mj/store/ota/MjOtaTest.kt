package mj.store.ota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MjOtaTest {
    private fun release(tag: String, draft: Boolean = false, pre: Boolean = false, url: String =
        "https://github.com/Mouade70/mj-store/releases/download/$tag/mj-store.apk") = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$pre,"body":"notes","html_url":"https://github.com/Mouade70/mj-store/releases/tag/$tag",
         "assets":[{"name":"mj-store.apk","size":7756303,"digest":"sha256:611f2340b019e5ba7c0ad63bdbe1e03c427d133ce207d8962d529aefeab280dd","browser_download_url":"$url"}]}
    """.trimIndent()

    @Test fun newerReleaseParsedWithDigest() {
        val u = MjOta.parseUpdate("[${release("v2.2.0")}]", "2.1.0")!!
        assertEquals("2.2.0", u.version); assertEquals(7756303L, u.sizeBytes)
        assertEquals("611f2340b019e5ba7c0ad63bdbe1e03c427d133ce207d8962d529aefeab280dd", u.sha256)
        assertEquals("MJStore_2.2.0.apk", u.fileName)
    }
    @Test fun sameOrOlderIsUpToDate() {
        assertNull(MjOta.parseUpdate("[${release("v2.1.0")}]", "2.1.0"))
        assertNull(MjOta.parseUpdate("[${release("v2.0.0")}]", "2.1.0"))
    }
    @Test fun draftPrereleaseAndForeignAssetsSkipped() {
        assertNull(MjOta.parseUpdate("[${release("v9.0.0", draft = true)}]", "2.1.0"))
        assertNull(MjOta.parseUpdate("[${release("v9.0.0", pre = true)}]", "2.1.0"))
        assertTrue(MjOta.parseUpdate("[${release("v9.0.0", pre = true)}]", "2.1.0", allowPrerelease = true) != null)
        assertNull(MjOta.parseUpdate("[${release("v9.0.0", url = "https://github.com/RookieEnough/Orion-Store/releases/download/v9/x.apk")}]", "2.1.0"))
    }
    private fun splitRelease(tag: String) = """
        {"tag_name":"$tag","draft":false,"prerelease":false,"body":"notes","html_url":"https://github.com/Mouade70/mj-store/releases/tag/$tag",
         "assets":[
          {"name":"mj-store-5.2.0-arm64-v8a.apk","size":111,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://github.com/Mouade70/mj-store/releases/download/$tag/mj-store-5.2.0-arm64-v8a.apk"},
          {"name":"mj-store-5.2.0-armeabi-v7a.apk","size":222,"digest":"sha256:${"b".repeat(64)}","browser_download_url":"https://github.com/Mouade70/mj-store/releases/download/$tag/mj-store-5.2.0-armeabi-v7a.apk"},
          {"name":"mj-store-5.2.0-x86_64.apk","size":333,"digest":"sha256:${"c".repeat(64)}","browser_download_url":"https://github.com/Mouade70/mj-store/releases/download/$tag/mj-store-5.2.0-x86_64.apk"}]}
    """.trimIndent()

    @Test fun splitAssetMatchesDeviceAbi() {
        val json = "[${splitRelease("v5.2.0")}]"
        assertEquals(111L, MjOta.parseUpdate(json, "5.1.0", abis = listOf("arm64-v8a", "armeabi-v7a"))!!.sizeBytes)
        assertEquals(222L, MjOta.parseUpdate(json, "5.1.0", abis = listOf("armeabi-v7a"))!!.sizeBytes)
        assertEquals(333L, MjOta.parseUpdate(json, "5.1.0", abis = listOf("x86_64"))!!.sizeBytes)
        // No ABI info: first asset (arm64 primary), as pre-split OTA behaved.
        assertEquals(111L, MjOta.parseUpdate(json, "5.1.0")!!.sizeBytes)
        // Only other-ABI assets: no update offered rather than a broken install.
        assertNull(MjOta.parseUpdate(json, "5.1.0", abis = listOf("riscv64")))
    }

    private fun assetsRelease(tag: String, assets: List<Pair<String, Long>>) = """
        {"tag_name":"$tag","draft":false,"prerelease":false,"body":"notes","html_url":"https://github.com/Mouade70/mj-store/releases/tag/$tag",
         "assets":[${assets.joinToString(",") { (name, size) ->
            """{"name":"$name","size":$size,"digest":"sha256:${"d".repeat(64)}","browser_download_url":"https://github.com/Mouade70/mj-store/releases/download/$tag/$name"}"""
         }}]}
    """.trimIndent()

    @Test fun x86DeviceNeverGetsX8664Asset() {
        // Substring matching would offer x86_64 to an x86-only device ("x86"
        // is inside "x86_64"); token matching must pick the exact x86 asset,
        // and offer nothing when only x86_64 exists.
        val both = "[${assetsRelease("v5.3.0", listOf(
            "mj-store-5.3.0-x86_64.apk" to 333L,
            "mj-store-5.3.0-x86.apk" to 444L,
        ))}]"
        assertEquals(444L, MjOta.parseUpdate(both, "5.2.0", abis = listOf("x86"))!!.sizeBytes)
        assertEquals(333L, MjOta.parseUpdate(both, "5.2.0", abis = listOf("x86_64", "x86"))!!.sizeBytes)
        val only64 = "[${assetsRelease("v5.3.0", listOf("mj-store-5.3.0-x86_64.apk" to 333L))}]"
        assertNull(MjOta.parseUpdate(only64, "5.2.0", abis = listOf("x86")))
        assertNull(MjOta.parseUpdate(only64, "5.2.0", abis = listOf("armeabi-v7a")))
    }

    @Test fun deviceAbiPreferenceOrderWinsOverAssetOrder() {
        // Assets listed v7-first; an arm64 phone (which also runs v7) must
        // still get the arm64 split, a v7 phone the v7 split.
        val json = "[${assetsRelease("v5.3.0", listOf(
            "mj-store-5.3.0-armeabi-v7a.apk" to 222L,
            "mj-store-5.3.0-arm64-v8a.apk" to 111L,
        ))}]"
        assertEquals(111L, MjOta.parseUpdate(json, "5.2.0", abis = listOf("arm64-v8a", "armeabi-v7a"))!!.sizeBytes)
        assertEquals(222L, MjOta.parseUpdate(json, "5.2.0", abis = listOf("armeabi-v7a"))!!.sizeBytes)
    }

    @Test fun universalAssetIsFallbackForUnknownAbi() {
        val json = "[${assetsRelease("v5.3.0", listOf(
            "mj-store-5.3.0-arm64-v8a.apk" to 111L,
            "mj-store-5.3.0.apk" to 999L,
        ))}]"
        assertEquals(999L, MjOta.parseUpdate(json, "5.2.0", abis = listOf("riscv64"))!!.sizeBytes)
        // But a matching split always beats universal.
        assertEquals(111L, MjOta.parseUpdate(json, "5.2.0", abis = listOf("arm64-v8a"))!!.sizeBytes)
    }

    @Test fun oldCallerWithoutAbiInfoGetsArm64WhereverItSits() {
        // Pre-split installs pass no ABIs: arm64 must win even when uploaded
        // last, universal next, never "whatever came first".
        val v7First = "[${assetsRelease("v5.3.0", listOf(
            "mj-store-5.3.0-armeabi-v7a.apk" to 222L,
            "mj-store-5.3.0-x86_64.apk" to 333L,
            "mj-store-5.3.0-arm64-v8a.apk" to 111L,
        ))}]"
        assertEquals(111L, MjOta.parseUpdate(v7First, "5.2.0")!!.sizeBytes)
        val universalFirst = "[${assetsRelease("v5.3.0", listOf(
            "mj-store-5.3.0-armeabi-v7a.apk" to 222L,
            "mj-store-5.3.0.apk" to 999L,
        ))}]"
        assertEquals(999L, MjOta.parseUpdate(universalFirst, "5.2.0")!!.sizeBytes)
    }

    @Test fun missingAbiInNewestReleaseFallsBackToOlderMatchingRelease() {
        // v5.3.0 ships arm64 only; a v7 phone on 5.1.0 should be offered the
        // v5.2.0 v7 split, not nothing and not the arm64 APK — in either order.
        val newest = assetsRelease("v5.3.0", listOf("mj-store-5.3.0-arm64-v8a.apk" to 111L))
        val older = assetsRelease("v5.2.0", listOf(
            "mj-store-5.2.0-arm64-v8a.apk" to 110L,
            "mj-store-5.2.0-armeabi-v7a.apk" to 220L,
        ))
        for (json in listOf("[$newest,$older]", "[$older,$newest]")) {
            val u = MjOta.parseUpdate(json, "5.1.0", abis = listOf("armeabi-v7a"))!!
            assertEquals("5.2.0", u.version)
            assertEquals(220L, u.sizeBytes)
        }
        // And an arm64 phone gets the newest.
        val u = MjOta.parseUpdate("[$newest,$older]", "5.1.0", abis = listOf("arm64-v8a"))!!
        assertEquals("5.3.0", u.version)
    }

    @Test fun malformedDigestIsDroppedNotTrusted() {
        val bad = """
        [{"tag_name":"v5.3.0","draft":false,"prerelease":false,"body":"","html_url":"",
          "assets":[{"name":"mj-store-5.3.0-arm64-v8a.apk","size":1,
                     "digest":"sha256:${"z".repeat(64)}",
                     "browser_download_url":"https://github.com/Mouade70/mj-store/releases/download/v5.3.0/mj-store-5.3.0-arm64-v8a.apk"}]}]
        """.trimIndent()
        assertNull(MjOta.parseUpdate(bad, "5.2.0", abis = listOf("arm64-v8a"))!!.sha256)
    }

    @Test fun versionCompareNumeric() {
        assertTrue(MjOta.compareVersions("2.10.0", "2.9.9") > 0)
        assertEquals(0, MjOta.compareVersions("v2.1.0", "2.1"))
    }
    @Test fun sha256OfFile() {
        val f = File.createTempFile("ota", ".bin").apply { writeBytes("mj".toByteArray()) }
        assertEquals("9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08".length, MjOta.sha256(f).length)
        f.delete()
    }
}
