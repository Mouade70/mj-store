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
    }
}
