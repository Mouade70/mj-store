package mj.store.data

import com.orion.store.data.AppItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MjSourcesTest {

    // Shaped like a real index-v2.json: versions keyed by hash, file names repo-relative
    // (APK with a leading slash, icon/screenshots without), localized metadata maps.
    private val index = """
    {
      "repo": {"name": "Guardian Project Official Releases", "address": "https://guardianproject.info/fdroid/repo"},
      "packages": {
        "org.example.chat": {
          "metadata": {
            "added": 1700000000000, "lastUpdated": 1735689600000,
            "categories": ["Internet", "Security"],
            "author": {"name": "Example Team", "email": "team@example.org"},
            "license": "GPL-3.0-only",
            "sourceCode": "https://github.com/example/chat",
            "webSite": "https://example.org/chat",
            "changelog": "https://example.org/chat/changelog",
            "name": {"de": "Beispiel Chat", "en-US": "Example Chat"},
            "summary": {"en-US": "Chat securely"},
            "description": {"en-US": "<p>Chat <b>securely</b> &amp; privately.</p><p>Second paragraph.</p>"},
            "icon": {"en-US": {"name": "org.example.chat/en-US/icon.png", "sha256": "aa", "size": 1234}},
            "screenshots": {
              "sevenInch": {"en-US": [{"name": "org.example.chat/en-US/sevenInchScreenshots/1.png"}]},
              "phone": {"en-US": [
                {"name": "org.example.chat/en-US/phoneScreenshots/1.png"},
                {"name": "org.example.chat/en-US/phoneScreenshots/2.png"}
              ]}
            }
          },
          "versions": {
            "hash-old": {
              "added": 1735689600000,
              "file": {"name": "/org.example.chat_10.apk", "sha256": "bb", "size": 1048576},
              "manifest": {"versionName": "1.0", "versionCode": 10, "nativecode": ["arm64-v8a"]}
            },
            "hash-new": {
              "added": 1700000000000,
              "file": {"name": "/org.example.chat_20.apk", "sha256": "cc", "size": 5242880},
              "manifest": {"versionName": "2.0", "versionCode": 20, "nativecode": ["arm64-v8a", "armeabi-v7a"]}
            },
            "hash-bundle": {
              "added": 1740000000000,
              "file": {"name": "/org.example.chat_30.apks", "sha256": "dd", "size": 999},
              "manifest": {"versionName": "3.0", "versionCode": 30}
            }
          }
        },
        "org.example.francais": {
          "metadata": {
            "categories": ["Reading"],
            "name": {"fr": "Lecteur"},
            "summary": {"fr": "Lire des livres"}
          },
          "versions": {
            "hash-fr": {
              "added": 1735689600,
              "file": {"name": "/org.example.francais_5.apk", "size": 2048},
              "manifest": {"versionName": "0.5", "versionCode": 5}
            }
          }
        },
        "org.example.broken": {
          "metadata": {"name": {"en-US": "No APK"}},
          "versions": {}
        }
      }
    }
    """.trimIndent()

    @Test fun parsesIndexV2ToAppItem() {
        val apps = MjSources.parseIndex(index, MjSources.GUARDIAN)
        assertEquals(listOf("Example Chat", "Lecteur"), apps.map { it.name })

        val chat = apps[0]
        assertEquals("source:guardian:org.example.chat", chat.id)
        assertEquals("org.example.chat", chat.packageName)
        // Summary is not repeated when the description already opens with it.
        assertEquals("Chat securely & privately.\n\nSecond paragraph.", chat.description)
        assertEquals("https://guardianproject.info/fdroid/repo/org.example.chat/en-US/icon.png", chat.icon)
        assertEquals(
            listOf(
                "https://guardianproject.info/fdroid/repo/org.example.chat/en-US/phoneScreenshots/1.png",
                "https://guardianproject.info/fdroid/repo/org.example.chat/en-US/phoneScreenshots/2.png",
                "https://guardianproject.info/fdroid/repo/org.example.chat/en-US/sevenInchScreenshots/1.png",
            ),
            chat.screenshots,
        )
        assertEquals("Internet", chat.category)
        assertEquals("Example Team", chat.author)
        assertEquals(listOf("Guardian Project"), chat.tags)
        assertEquals("https://example.org/chat/changelog", chat.releaseNotes)
        assertEquals("https://example.org/chat", chat.officialSite)
        assertEquals("https://github.com/example/chat", chat.repoUrl)

        // Highest versionCode among .apk files wins, even though 1.0 was added later
        // and a 3.0 .apks bundle exists.
        assertEquals("2.0", chat.version)
        assertEquals("2.0", chat.latestVersion)
        assertEquals("https://guardianproject.info/fdroid/repo/org.example.chat_20.apk", chat.downloadUrl)
        assertEquals("5 MB", chat.size)

        val stable = chat.availableVersions.single()
        assertEquals("Stable", stable.type)
        assertEquals("2.0", stable.version)
        assertEquals(20L, stable.versionCode)
        assertEquals("2023-11-14", stable.date)
        val variant = stable.variants.single()
        assertEquals(chat.downloadUrl, variant.url)
        assertEquals(5242880L, variant.size)
        assertEquals("2023-11-14", variant.date)
        assertEquals("org.example.chat_20.apk", variant.name)
        assertEquals("ARMv8a / ARMv7a", variant.arch)
        assertEquals(listOf(variant), chat.variants)
    }

    @Test fun fallsBackToAnyLocaleAndDefaults() {
        val lecteur = MjSources.parseIndex(index, MjSources.GUARDIAN)[1]
        assertEquals("source:guardian:org.example.francais", lecteur.id)
        assertEquals("Lire des livres", lecteur.description)
        assertEquals("", lecteur.icon)
        assertEquals("Reading", lecteur.category)
        assertEquals("Unknown", lecteur.author)
        assertNull(lecteur.releaseNotes)
        assertEquals("Universal", lecteur.variants.single().arch)
        // Seconds-based `added` is tolerated: 1735689600 -> 2025-01-01 UTC.
        assertEquals("2025-01-01", lecteur.availableVersions.single().date)
    }

    @Test fun garbageBodyParsesToEmpty() {
        assertTrue(MjSources.parseIndex("not json", MjSources.MICROG).isEmpty())
        assertTrue(MjSources.parseIndex("""{"repo":{}}""", MjSources.MICROG).isEmpty())
        assertTrue(MjSources.parseIndex("", MjSources.IZZY).isEmpty())
    }

    @Test fun dedupeByPackageAgainstExistingAndWithinIncoming() {
        val parsed = MjSources.parseIndex(index, MjSources.GUARDIAN)
        val existing = listOf(AppItem(id = "catalog-chat", packageName = "Org.Example.Chat"))
        assertEquals(listOf("Lecteur"), MjSources.dedupe(parsed, existing).map { it.name })
        // First occurrence wins inside the incoming list too.
        assertEquals(parsed, MjSources.dedupe(parsed + parsed))
        assertEquals(existing + parsed.drop(1), MjSources.merge(existing, parsed))
    }

    @Test fun resolveIsHttpsOnly() {
        // http:// file names are upgraded, other schemes and protocol-relative
        // names are demoted to repo-relative paths, metadata links drop
        // non-HTTPS schemes entirely.
        val hostile = """
        {"packages":{
          "org.example.http":{"metadata":{"name":{"en-US":"Http"},
              "sourceCode":"http://example.org/src","webSite":"javascript:alert(1)"},
            "versions":{"h":{"added":1735689600000,
              "file":{"name":"http://cdn.example.org/http_1.apk","size":10},
              "manifest":{"versionName":"1","versionCode":1}}}},
          "org.example.file":{"metadata":{"name":{"en-US":"File"}},
            "versions":{"h":{"added":1735689600000,
              "file":{"name":"file:///etc/passwd.apk","size":10},
              "manifest":{"versionName":"1","versionCode":1}}}},
          "org.example.proto":{"metadata":{"name":{"en-US":"Proto"}},
            "versions":{"h":{"added":1735689600000,
              "file":{"name":"//evil.example.org/proto_1.apk","size":10},
              "manifest":{"versionName":"1","versionCode":1}}}}
        }}
        """.trimIndent()
        val apps = MjSources.parseIndex(hostile, MjSources.GUARDIAN).associateBy { it.packageName }
        assertEquals("https://cdn.example.org/http_1.apk", apps["org.example.http"]!!.downloadUrl)
        assertEquals("https://example.org/src", apps["org.example.http"]!!.repoUrl)
        assertNull(apps["org.example.http"]!!.officialSite)
        assertEquals(
            "https://guardianproject.info/fdroid/repo/etc/passwd.apk",
            apps["org.example.file"]!!.downloadUrl,
        )
        assertEquals(
            "https://guardianproject.info/fdroid/repo/evil.example.org/proto_1.apk",
            apps["org.example.proto"]!!.downloadUrl,
        )
        assertTrue(apps.values.all { it.downloadUrl.startsWith("https://") })
    }

    @Test fun sourcesAreTheThreeVerifiedRepos() {
        assertEquals(listOf("guardian", "microg", "izzy"), MjSources.ALL.map { it.id })
        assertEquals("https://guardianproject.info/fdroid/repo/index-v2.json", MjSources.GUARDIAN.indexUrl)
        assertEquals("https://microg.org/fdroid/repo/index-v2.json", MjSources.MICROG.indexUrl)
        assertEquals("https://apt.izzysoft.de/fdroid/repo/index-v2.json", MjSources.IZZY.indexUrl)
        assertEquals(MjSources.IZZY, MjSources.byId("izzy"))
        assertNull(MjSources.byId("fdroid"))
        // v5.3: every source carries its pinned signing fingerprint.
        assertEquals(
            "B7C2EEFD8DAC7806AF67DFCD92EB18126BC08312A7F2D6F3862E46013C7A6135",
            MjSources.GUARDIAN.fingerprintSha256,
        )
        assertTrue(MjSources.ALL.all { it.fingerprintSha256.matches(Regex("[0-9A-F]{64}")) })
        assertEquals(
            "https://guardianproject.info/fdroid/repo/entry.jar",
            MjSources.GUARDIAN.entryJarUrl,
        )
    }

    // ------------------------------------------------ ABI-aware selection

    /**
     * KDE/SimpleX shape: one version split per ABI with ABI-offset
     * versionCodes (arm64 highest), plus an older release whose arm64 split
     * out-codes the newer release's v7 split, plus an arm64-only app.
     */
    private val splitIndex = """
    {"packages":{
      "org.kde.example":{
        "metadata":{"name":{"en-US":"KDE Example"}},
        "versions":{
          "a":{"added":1735689600000,"file":{"name":"/kde_24083.apk","size":300},
               "manifest":{"versionName":"24.8","versionCode":24083,"nativecode":["arm64-v8a"]}},
          "b":{"added":1740000000000,"file":{"name":"/kde_24123.apk","size":310},
               "manifest":{"versionName":"24.12","versionCode":24123,"nativecode":["arm64-v8a"]}},
          "c":{"added":1740000000000,"file":{"name":"/kde_24122.apk","size":290},
               "manifest":{"versionName":"24.12","versionCode":24122,"nativecode":["armeabi-v7a"]}},
          "d":{"added":1740000000000,"file":{"name":"/kde_24124.apk","size":330},
               "manifest":{"versionName":"24.12","versionCode":24124,"nativecode":["x86_64"]}},
          "e":{"added":1740000000000,"file":{"name":"/kde_24121.apk","size":280},
               "manifest":{"versionName":"24.12","versionCode":24121,"nativecode":["x86"]}}
        }},
      "chat.simplex.example":{
        "metadata":{"name":{"en-US":"SimpleX Example"}},
        "versions":{
          "a":{"added":1740000000000,"file":{"name":"/simplex_arm64.apk","size":100},
               "manifest":{"versionName":"6.3","versionCode":6303,"nativecode":["arm64-v8a"],
                           "usesSdk":{"minSdkVersion":26,"targetSdkVersion":35}}},
          "b":{"added":1740000000000,"file":{"name":"/simplex_v7.apk","size":90},
               "manifest":{"versionName":"6.3","versionCode":6302,"nativecode":["armeabi-v7a"],
                           "usesSdk":{"minSdkVersion":26,"targetSdkVersion":35}}}
        }},
      "org.example.universal":{
        "metadata":{"name":{"en-US":"Universal"}},
        "versions":{
          "a":{"added":1740000000000,"file":{"name":"/uni_10.apk","size":50},
               "manifest":{"versionName":"1.0","versionCode":10}}
        }}
    }}
    """.trimIndent()

    private fun splitApps(abis: List<String>, sdk: Int = 35) =
        MjSources.parseIndex(splitIndex, MjExtraSources.KDE.source, abis, sdk)
            .associateBy { it.packageName }

    @Test fun arm64DeviceGetsArm64SplitOfNewestVersion() {
        val apps = splitApps(listOf("arm64-v8a", "armeabi-v7a", "armeabi"))
        val kde = apps["org.kde.example"]!!
        assertEquals("24.12", kde.version)
        assertTrue(kde.downloadUrl.endsWith("/kde_24123.apk"))
        // Variants: compatible builds of 24.12 only, best (arm64) first.
        assertEquals(
            listOf("kde_24123.apk", "kde_24122.apk"),
            kde.variants.map { it.name },
        )
        assertTrue(apps["chat.simplex.example"]!!.downloadUrl.endsWith("/simplex_arm64.apk"))
        assertTrue(apps["org.example.universal"]!!.downloadUrl.endsWith("/uni_10.apk"))
    }

    @Test fun v7DeviceNeverGetsArm64Split() {
        val apps = splitApps(listOf("armeabi-v7a", "armeabi"))
        val kde = apps["org.kde.example"]!!
        // Newest versionName wins over the older arm64 split's higher code,
        // and within 24.12 only the v7 build is installable here.
        assertEquals("24.12", kde.version)
        assertTrue(kde.downloadUrl.endsWith("/kde_24122.apk"))
        assertEquals(listOf("kde_24122.apk"), kde.variants.map { it.name })
        assertTrue(apps["chat.simplex.example"]!!.downloadUrl.endsWith("/simplex_v7.apk"))
    }

    @Test fun x86DevicesGetTheirExactSplit() {
        val x64 = splitApps(listOf("x86_64", "x86"))
        assertTrue(x64["org.kde.example"]!!.downloadUrl.endsWith("/kde_24124.apk"))
        // No x86 build of SimpleX: the app is not offered at all, rather than
        // offering an ARM APK that fails at install time.
        assertNull(x64["chat.simplex.example"])
        val x86 = splitApps(listOf("x86"))
        assertTrue(x86["org.kde.example"]!!.downloadUrl.endsWith("/kde_24121.apk"))
    }

    @Test fun minSdkFiltersNewerBuilds() {
        // SimpleX splits need API 26; an API 24 phone gets no SimpleX, but the
        // universal app (no minSdk declared) still shows.
        val apps = splitApps(listOf("arm64-v8a"), sdk = 24)
        assertNull(apps["chat.simplex.example"])
        assertTrue(apps.containsKey("org.example.universal"))
        assertTrue(apps.containsKey("org.kde.example"))
    }

    @Test fun unknownDeviceKeepsLegacySelection() {
        // Empty ABIs (legacy caller): no filtering, newest version, highest code.
        val apps = MjSources.parseIndex(splitIndex, MjExtraSources.KDE.source)
            .associateBy { it.packageName }
        assertTrue(apps["org.kde.example"]!!.downloadUrl.endsWith("/kde_24124.apk"))
        assertEquals("24.12", apps["org.kde.example"]!!.version)
    }
}
