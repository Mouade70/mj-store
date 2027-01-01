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
