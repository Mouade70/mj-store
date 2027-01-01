package mj.store.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MjExtraSourcesTest {

    @Test fun extraSourcesAreVerifiedAndWellFormed() {
        assertEquals(
            listOf("fdroid", "bitwarden", "briar", "newpipe", "molly", "kde", "simplex"),
            MjExtraSources.ALL.map { it.source.id },
        )
        for (info in MjExtraSources.ALL) {
            assertTrue(info.source.repoUrl.startsWith("https://"))
            assertTrue(info.source.repoUrl.endsWith("/"))
            assertTrue(info.source.indexUrl.endsWith("/index-v2.json"))
            // SHA-256 fingerprints are 64 hex chars.
            assertTrue(info.fingerprintSha256.matches(Regex("[0-9A-F]{64}")))
            assertTrue(info.homepage.startsWith("https://"))
            assertTrue(info.blurb.isNotBlank())
        }
        // No id collides with the existing three sources.
        val existing = MjSources.ALL.map { it.id }.toSet()
        assertTrue(MjExtraSources.ALL.none { it.source.id in existing })
        assertEquals(
            MjSources.ALL.size + MjExtraSources.ALL.size,
            MjExtraSources.allKnownSources().map { it.id }.distinct().size,
        )
    }

    @Test fun heavyAndBetaSourcesAreNeverDefaultOn() {
        assertEquals(MjIndexWeight.HEAVY, MjExtraSources.FDROID.weight)
        assertEquals(
            setOf("bitwarden", "briar", "newpipe", "molly"),
            MjExtraSources.RECOMMENDED_DEFAULT_IDS,
        )
        assertTrue("fdroid" !in MjExtraSources.RECOMMENDED_DEFAULT_IDS)
        assertTrue("simplex" !in MjExtraSources.RECOMMENDED_DEFAULT_IDS)
        assertTrue("kde" !in MjExtraSources.RECOMMENDED_DEFAULT_IDS)
    }

    @Test fun defaultsAreLightOnHeavyAndPerAbiOff() {
        assertEquals(
            setOf("guardian", "microg", "bitwarden", "briar", "newpipe", "molly"),
            MjExtraSources.DEFAULT_ENABLED_IDS,
        )
        for (off in listOf("fdroid", "izzy", "kde", "simplex")) {
            assertTrue(off, off !in MjExtraSources.DEFAULT_ENABLED_IDS)
        }
        // Merge priority: official project repos before the big aggregators.
        assertEquals(
            listOf("guardian", "microg", "bitwarden", "briar", "newpipe", "molly", "kde", "simplex", "izzy", "fdroid"),
            MjExtraSources.ORDERED.map { it.id },
        )
        assertTrue(MjExtraSources.isLargeIndex("fdroid"))
        assertTrue(MjExtraSources.isLargeIndex("izzy"))
        assertTrue(!MjExtraSources.isLargeIndex("bitwarden"))
    }

    @Test fun knownByIdCoversOldAndNew() {
        assertEquals(MjSources.GUARDIAN, MjExtraSources.knownById("guardian"))
        assertEquals(MjExtraSources.BITWARDEN.source, MjExtraSources.knownById("bitwarden"))
        assertNull(MjExtraSources.knownById("nope"))
        assertNull(MjExtraSources.byId("guardian"))
    }

    @Test fun extraIndexParsesThroughExistingParser() {
        // The extra sources must be plain MjSource values the existing index-v2
        // parser already understands — no second parsing path.
        val index = """
        {"packages":{"com.x8bit.bitwarden":{
          "metadata":{"name":{"en-US":"Bitwarden"},"summary":{"en-US":"Password manager"},
                      "license":"GPL-3.0-only"},
          "versions":{"h":{"added":1735689600000,
            "file":{"name":"/com.x8bit.bitwarden_22118.apk","size":1048576},
            "manifest":{"versionName":"2026.12.0","versionCode":22118}}}}
        }}
        """.trimIndent()
        val apps = MjSources.parseIndex(index, MjExtraSources.BITWARDEN.source)
        assertEquals(1, apps.size)
        assertEquals("source:bitwarden:com.x8bit.bitwarden", apps[0].id)
        assertEquals(listOf("Bitwarden"), apps[0].tags)
        assertEquals(
            "https://mobileapp.bitwarden.com/fdroid/repo/com.x8bit.bitwarden_22118.apk",
            apps[0].downloadUrl,
        )
    }
}

class MjForgeReleasesTest {

    private val github = """
    [
      {"tag_name":"v2.0.0","draft":false,"prerelease":false,"published_at":"2026-12-01T10:00:00Z",
       "body":"Stable notes","assets":[
         {"name":"app-arm64-v8a.apk","browser_download_url":"https://github.com/o/r/releases/download/v2.0.0/app-arm64-v8a.apk","size":5242880},
         {"name":"app-armeabi-v7a.apk","browser_download_url":"https://github.com/o/r/releases/download/v2.0.0/app-armeabi-v7a.apk","size":4194304},
         {"name":"checksums.txt","browser_download_url":"https://github.com/o/r/releases/download/v2.0.0/checksums.txt","size":128},
         {"name":"evil.apk","browser_download_url":"http://example.org/evil.apk","size":1}
       ]},
      {"tag_name":"v2.1.0-beta1","draft":false,"prerelease":true,"published_at":"2026-12-20T10:00:00Z",
       "assets":[{"name":"app.apk","browser_download_url":"https://github.com/o/r/releases/download/v2.1.0-beta1/app.apk","size":100}]},
      {"tag_name":"v9.9.9","draft":true,"prerelease":false,"published_at":"2026-12-21T10:00:00Z",
       "assets":[{"name":"app.apk","browser_download_url":"https://github.com/o/r/releases/download/v9.9.9/app.apk","size":100}]},
      {"tag_name":"v1.0.0","draft":false,"prerelease":false,"published_at":"2026-01-01T10:00:00Z","assets":[]}
    ]
    """.trimIndent()

    @Test fun githubReleasesKeepOnlyStableApks() {
        val versions = MjForgeReleases.parseReleases(MjForge.GITHUB, github)
        assertEquals(1, versions.size)
        val v = versions[0]
        assertEquals("Stable", v.type)
        assertEquals("2.0.0", v.version)
        assertEquals("v2.0.0", v.tag)
        assertEquals("2026-12-01", v.date)
        assertEquals("Stable notes", v.notes)
        assertEquals(listOf("ARMv8a", "ARMv7a"), v.variants.map { it.arch })
        assertEquals(5242880L, v.variants[0].size)
    }

    @Test fun prereleasesOnlyOnRequestDraftsNever() {
        val versions = MjForgeReleases.parseReleases(MjForge.GITHUB, github, includePrereleases = true)
        assertEquals(listOf("2.0.0", "2.1.0-beta1"), versions.map { it.version })
        assertEquals("Beta", versions[1].type)
        assertEquals("Universal", versions[1].variants.single().arch)
    }

    @Test fun gitlabAssetLinks() {
        val gitlab = """
        [{"tag_name":"1.5","released_at":"2026-11-02T08:00:00.000Z","upcoming_release":false,
          "description":"GitLab notes","assets":{"links":[
            {"name":"app-x86_64.apk","url":"https://gitlab.com/g/p/-/releases/1.5/downloads/app-x86_64.apk","link_type":"package"},
            {"name":"screenshot.png","url":"https://gitlab.com/g/p/-/releases/1.5/downloads/screenshot.png","link_type":"image"}
          ]}}]
        """.trimIndent()
        val v = MjForgeReleases.parseReleases(MjForge.GITLAB, gitlab).single()
        assertEquals("1.5", v.version)
        assertEquals("2026-11-02", v.date)
        assertEquals("GitLab notes", v.notes)
        assertEquals(listOf("x86_64"), v.variants.map { it.arch })
        assertNull(v.variants.single().size)
    }

    @Test fun codebergAssetsShareGithubShape() {
        val codeberg = """
        [{"tag_name":"v3.0","draft":false,"prerelease":false,"published_at":"2026-10-03T00:00:00Z",
          "assets":[{"name":"app.apk","browser_download_url":"https://codeberg.org/o/r/releases/download/v3.0/app.apk","size":2048,"download_count":7}]}]
        """.trimIndent()
        val v = MjForgeReleases.parseReleases(MjForge.CODEBERG, codeberg).single()
        assertEquals("3.0", v.version)
        assertEquals(2048L, v.variants.single().size)
    }

    @Test fun garbageBodyParsesToEmpty() {
        assertTrue(MjForgeReleases.parseReleases(MjForge.GITHUB, "not json").isEmpty())
        assertTrue(MjForgeReleases.parseReleases(MjForge.GITLAB, "{}").isEmpty())
        assertTrue(MjForgeReleases.parseReleases(MjForge.CODEBERG, "").isEmpty())
    }

    @Test fun releasesApiUrls() {
        assertEquals(
            "https://api.github.com/repos/TeamNewPipe/NewPipe/releases?per_page=10",
            MjForgeReleases.releasesApiUrl(MjForge.GITHUB, "TeamNewPipe", "NewPipe"),
        )
        assertEquals(
            "https://codeberg.org/api/v1/repos/forgejo/forgejo/releases?limit=50",
            MjForgeReleases.releasesApiUrl(MjForge.CODEBERG, "forgejo", "forgejo", perPage = 500),
        )
        assertEquals(
            "https://gitlab.com/api/v4/projects/group%2Fsub%2Fapp/releases?per_page=10",
            MjForgeReleases.releasesApiUrl(MjForge.GITLAB, "group/sub", "app"),
        )
        assertNull(MjForgeReleases.releasesApiUrl(MjForge.GITHUB, "../etc", "app"))
        assertNull(MjForgeReleases.releasesApiUrl(MjForge.GITHUB, "o", "a/b"))
        assertNull(MjForgeReleases.releasesApiUrl(MjForge.CODEBERG, "", "app"))
        assertNull(MjForgeReleases.releasesApiUrl(MjForge.GITLAB, "group", ".."))
    }

    @Test fun archLabels() {
        assertEquals("ARMv8a", MjForgeReleases.archLabel("app_arm64.apk"))
        assertEquals("ARMv7a", MjForgeReleases.archLabel("app-armeabi-v7a.apk"))
        assertEquals("x86_64", MjForgeReleases.archLabel("app-x86_64.apk"))
        assertEquals("x86", MjForgeReleases.archLabel("app-x86.apk"))
        assertEquals("Universal", MjForgeReleases.archLabel("app.apk"))
    }

    @Test fun rateLimitBackoff() {
        val now = 1_700_000_000L
        // Success never backs off, even with low quota.
        assertNull(MjForgeReleases.backoffSeconds(200, mapOf("x-ratelimit-remaining" to "1"), now))
        // Retry-After wins.
        assertEquals(120L, MjForgeReleases.backoffSeconds(429, mapOf("Retry-After" to "120"), now))
        // Exhausted GitHub quota waits until reset.
        assertEquals(
            600L,
            MjForgeReleases.backoffSeconds(
                403,
                mapOf("x-ratelimit-remaining" to "0", "x-ratelimit-reset" to "${now + 600}"),
                now,
            ),
        )
        // Bare 429 waits a conservative minute; bare 403 (permission) does not retry.
        assertEquals(60L, MjForgeReleases.backoffSeconds(429, emptyMap(), now))
        assertNull(MjForgeReleases.backoffSeconds(403, emptyMap(), now))
        // GitLab header spelling.
        val limit = MjForgeReleases.rateLimit(
            mapOf("RateLimit-Remaining" to "0", "RateLimit-Reset" to "${now + 30}"),
        )
        assertEquals(0L, limit.remaining)
        assertEquals(now + 30, limit.resetEpochSec)
    }
}
