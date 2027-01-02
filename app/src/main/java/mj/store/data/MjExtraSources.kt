package mj.store.data

import com.orion.store.data.AppItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Additional legitimate F-Droid-style repositories for MJ Store, verified 2027-01-01
 * against each project's own site (see [MjSourceInfo.homepage]).
 *
 * Wired in since v5: every entry has a Settings toggle (Catalog Sources), the
 * light single-project repos are on by default, and [mj.store.ui.MjExtraApps]
 * fetches the enabled ones next to [MjSources.ALL], merged de-duplicated by
 * package against the main catalog. The heavy F-Droid main index stays opt-in;
 * KDE and SimpleX are opt-in too (SimpleX is a beta channel), but since v5.3
 * enabling them is safe: build selection is ABI-aware and every index is
 * signature-verified before parsing.
 *
 * Trust notes that apply to every entry, including the existing three in [MjSources]:
 * - Since v5.3 [MjSources.fetch] verifies the signed `entry.jar` against the
 *   pinned fingerprint in [MjSource.fingerprintSha256] and the index bytes
 *   against the SHA-256 pin inside it ([MjIndexVerifier]), failing closed.
 *   Fingerprints below were taken from each project's own site (see
 *   [MjSourceInfo.homepage]); a repo that rotates its key will fail visibly
 *   in Settings health until the pin is updated here — that is the point.
 * - Per-app `license` / `antiFeatures` metadata exists in index-v2 but [MjSources]
 *   does not surface it yet; apps are not all under one licence just because the
 *   repository is official (e.g. Bitwarden's client is GPL-3.0, Molly is AGPL-3.0).
 * - Per-ABI split repos (KDE, SimpleX): [MjSources.parseIndex] now filters by
 *   device ABI + minSdk and picks by versionName before versionCode, so the
 *   wrong-architecture build is never offered.
 */
enum class MjIndexWeight {
    /** Single-project repo: index is small, safe to refresh with the catalog. */
    LIGHT,

    /** Thousands of packages / tens of MB of JSON: explicit opt-in only. */
    HEAVY,
}

data class MjSourceInfo(
    val source: MjSource,
    /** Project page where the repo URL + fingerprint were verified. */
    val homepage: String,
    /** One-line, user-facing description (settings subtitle candidate). */
    val blurb: String,
    /** Approximate package count when the repo page states one; null when unverified. */
    val approxApps: Int?,
    val weight: MjIndexWeight,
    /** Safe to enable by default once wired into settings. */
    val defaultOn: Boolean,
    /** Caveat a maintainer must know before enabling; empty when none. */
    val note: String = "",
) {
    /** SHA-256 fingerprint of the repository signing key, as published by the project. */
    val fingerprintSha256: String get() = source.fingerprintSha256
}

object MjExtraSources {

    /**
     * The official F-Droid repository: ~5,302 apps (2027-01-01), everything built
     * from source and signed by F-Droid. Its index-v2.json was ~72 MB uncompressed
     * when measured in Nov 2026, so parsing it into a JsonElement tree on a phone is
     * a memory/data hazard. Keep it opt-in and prefer the `entry.json` diff chain
     * (RFC 7396 merge patches) or a streaming parser before enabling it for real.
     * The per-app display API (`https://f-droid.org/api/v1/packages/<id>`) is for
     * badges/display only per F-Droid docs, not for fetching or verifying apps.
     */
    val FDROID = MjSourceInfo(
        source = MjSource("fdroid", "F-Droid", "https://f-droid.org/repo/", "43238D512C1E5EB2D6569F4A3AFBF5523418B82E0A3ED1552770ABB9A9C9CCAB"),
        homepage = "https://f-droid.org/docs/All_our_APIs/",
        blurb = "Official F-Droid repository · thousands of free apps · very large index",
        approxApps = 5302,
        weight = MjIndexWeight.HEAVY,
        defaultOn = false,
        note = "index-v2.json ~72 MB uncompressed (Nov 2026); needs diff/streaming support first",
    )

    /** Official Bitwarden binaries; the F-Droid build has no Firebase push (manual sync). */
    val BITWARDEN = MjSourceInfo(
        source = MjSource("bitwarden", "Bitwarden", "https://mobileapp.bitwarden.com/fdroid/repo/", "BC54EA6FD1CD5175BCCCC47C561C5726E1C3ED7E686B6DB4B18BAC843A3EFE6C"),
        homepage = "https://mobileapp.bitwarden.com/fdroid/repo/index.html",
        blurb = "Bitwarden Password Manager · official build, no push sync",
        approxApps = 1,
        weight = MjIndexWeight.LIGHT,
        defaultOn = true,
    )

    /** Official Briar + Briar Mailbox binaries built by the Briar developers. */
    val BRIAR = MjSourceInfo(
        source = MjSource("briar", "Briar", "https://briarproject.org/fdroid/repo/", "1FB874BEE7276D28ECB2C9B06E8A122EC4BCB4008161436CE474C257CBF49BD6"),
        homepage = "https://briarproject.org/fdroid/repo/",
        blurb = "Briar messenger and Mailbox · official builds",
        approxApps = 2,
        weight = MjIndexWeight.LIGHT,
        defaultOn = true,
    )

    /**
     * Team NewPipe's upstream repo: updates land faster than in F-Droid main, but the
     * APK is signed with NewPipe's key, so it cannot update an F-Droid-signed install
     * in place (uninstall/reinstall, with a data backup, is required to switch).
     */
    val NEWPIPE = MjSourceInfo(
        source = MjSource("newpipe", "NewPipe", "https://archive.newpipe.net/fdroid/repo/", "E2402C78F9B97C6C89E97DB914A2751FDA1D02FE2039CC0897A462BDB57E7501"),
        homepage = "https://newpipe.net/FAQ/tutorials/install-add-fdroid-repo/",
        blurb = "NewPipe · faster updates direct from Team NewPipe",
        approxApps = 1,
        weight = MjIndexWeight.LIGHT,
        defaultOn = true,
        note = "different signing key than the F-Droid-main build; switching needs reinstall",
    )

    /**
     * Molly-FOSS repo (mirrors the project's GitHub releases). Molly also publishes a
     * non-FOSS repo at https://molly.im/fdroid/repo/ ; only one of the two should ever
     * be enabled, and the FOSS one matches MJ Store's free-software catalog.
     */
    val MOLLY = MjSourceInfo(
        source = MjSource("molly", "Molly", "https://molly.im/fdroid/foss/fdroid/repo/", "5198DAEF37FC23C14D5EE32305B2AF45787BD7DF2034DE33AD302BDB3446DF74"),
        homepage = "https://molly.im/fdroid/foss/repo/",
        blurb = "Molly (FOSS) · hardened Signal fork",
        approxApps = 1,
        weight = MjIndexWeight.LIGHT,
        defaultOn = true,
    )

    /** KDE's stable-release repo (Itinerary, NeoChat, Okular, …). Per-ABI split builds. */
    val KDE = MjSourceInfo(
        source = MjSource("kde", "KDE", "https://cdn.kde.org/android/stable-releases/fdroid/repo/", "13784BA6C80FF4E2181E55C56F961EED5844CEA16870D3B38D58780B85E1158F"),
        homepage = "https://github.com/KDE/itinerary",
        blurb = "KDE apps · stable releases from KDE",
        approxApps = null,
        weight = MjIndexWeight.LIGHT,
        defaultOn = false,
        note = "per-ABI split APKs; ABI-aware selection since v5.3, opt-in",
    )

    /**
     * SimpleX Chat's own repo carries developer-built **beta** versions; stable builds
     * come from F-Droid main. Per-ABI splits apply here too. Opt-in only.
     */
    val SIMPLEX = MjSourceInfo(
        source = MjSource("simplex", "SimpleX", "https://app.simplex.chat/fdroid/repo/", "9F358FF284D1F71656A2BFAF0E005DEAE6AA14143720E089F11FF2DDCFEB01BA"),
        homepage = "https://git.simplex.chat/simplex-chat/simplex-chat/src/commit/84fbff6148390f9418d31ecf3ed6efffa5cc365c/website/src/fdroid.html",
        blurb = "SimpleX Chat · developer beta builds",
        approxApps = 1,
        weight = MjIndexWeight.LIGHT,
        defaultOn = false,
        note = "beta channel (opt-in for that reason), per-ABI splits handled since v5.3; stable SimpleX is in F-Droid main",
    )

    val ALL: List<MjSourceInfo> = listOf(FDROID, BITWARDEN, BRIAR, NEWPIPE, MOLLY, KDE, SIMPLEX)

    /** Ids safe to turn on by default once settings rows exist for them. */
    val RECOMMENDED_DEFAULT_IDS: Set<String> =
        ALL.filter { it.defaultOn && it.weight == MjIndexWeight.LIGHT }.map { it.source.id }.toSet()

    fun byId(id: String): MjSourceInfo? = ALL.firstOrNull { it.source.id == id }

    /** Existing sources plus these, for a settings screen that lists everything known. */
    fun allKnownSources(): List<MjSource> = MjSources.ALL + ALL.map { it.source }

    /**
     * Every known source in merge-priority order: the main catalog wins first,
     * then small official repos, then the big aggregators (IzzyOnDroid, F-Droid
     * main) last — so an app offered by its own project repo is never shadowed
     * by an aggregator copy of the same package.
     */
    val ORDERED: List<MjSource> = listOf(
        MjSources.GUARDIAN, MjSources.MICROG,
        BITWARDEN.source, BRIAR.source, NEWPIPE.source, MOLLY.source,
        KDE.source, SIMPLEX.source,
        MjSources.IZZY, FDROID.source,
    )

    /** Default enabled set for a fresh install: light repos on; heavy F-Droid main,
     *  KDE and beta SimpleX opt-in (all signature-verified + ABI-aware when enabled). */
    val DEFAULT_ENABLED_IDS: Set<String> = setOf("guardian", "microg") + RECOMMENDED_DEFAULT_IDS

    /** True for sources whose index is large enough to respect the Wi-Fi-only setting. */
    fun isLargeIndex(id: String): Boolean = id == MjSources.IZZY.id || byId(id)?.weight == MjIndexWeight.HEAVY

    fun knownById(id: String): MjSource? = MjSources.byId(id) ?: byId(id)?.source

    /**
     * Fetches the enabled extra sources in parallel (same failure isolation as
     * [MjSources.fetchEnabled]: one broken repo never sinks the rest) and dedupes
     * against [existing] and within the result, in [ALL] order.
     *
     * [MjIndexWeight.HEAVY] sources are skipped unless [allowHeavy] is true, so
     * enabling "fdroid" in a stale settings set can never silently pull a ~72 MB
     * index on mobile data.
     */
    suspend fun fetchEnabledExtra(
        enabledIds: Set<String>,
        existing: Collection<AppItem> = emptyList(),
        allowHeavy: Boolean = false,
        abis: List<String> = emptyList(),
        sdkInt: Int = 0,
    ): List<AppItem> = coroutineScope {
        val infos = ALL.filter {
            it.source.id in enabledIds && (allowHeavy || it.weight != MjIndexWeight.HEAVY)
        }
        val results = infos.map { info ->
            async { runCatching { MjSources.fetch(info.source, abis, sdkInt) }.getOrDefault(emptyList()) }
        }.awaitAll()
        MjSources.dedupe(results.flatten(), existing)
    }
}
