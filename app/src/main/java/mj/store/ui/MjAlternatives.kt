package mj.store.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orion.store.data.AppItem
import com.orion.store.data.Platform
import com.orion.store.ui.MainViewModel

/**
 * Alternatives: free / open-source replacements for the daily apps people
 * actually search for (YouTube, Spotify, Instagram, WhatsApp, Chrome, …).
 *
 * Curated mapping only — nothing here invents a listing. Every pick names a
 * real catalog app by its catalog name(s) and package, verified against the
 * live Orion-Data catalog on 2027-01-01 (names/packages below are copied
 * from that feed; note the feed's quirks, e.g. "Libre Tube", "Signal
 * Android", "Thunderbird Android", "Brave nightly", "Florisboard").
 * [resolve] looks each pick up in the live catalog pool (main catalog +
 * extra F-Droid sources) and silently drops picks that are not there, so a
 * card only ever shows apps that can really be opened and installed.
 * MJ Music is the one special case: it is MJ's own featured app
 * ([MjFeatured.music]), always resolvable, and leads every music entry.
 *
 * Honesty rules for [MjAltPick.why]: say when the alternative is a different
 * network (Pixelfed, Mastodon, Signal), needs its own account/server
 * (Tutanota, Nextcloud, Immich, Jellyfin) or needs extensions (CloudStream)
 * instead of implying it is the same service for free.
 */

/** One suggested replacement. [names] are catalog display names, best first. */
data class MjAltPick(
    val names: List<String>,
    /** Catalog package name, or null when only the name is trustworthy. */
    val packageName: String?,
    /** Short, honest reason — including the caveat when there is one. */
    val why: String,
    /** MJ's own app (MJ Music): resolves to [MjFeatured.music], never dropped. */
    val featured: Boolean = false,
)

/** A daily app and its free alternatives, in curated order. */
data class MjAlternative(
    val id: String,
    /** Display name of the daily app, e.g. "YouTube". */
    val dailyApp: String,
    /** Search terms that should surface this card (lowercase). */
    val aliases: List<String>,
    /** One line under "Instead of X", e.g. "Same videos, no ads". */
    val tagline: String,
    val picks: List<MjAltPick>,
)

/** An [MjAlternative] whose picks were found in the catalog pool. */
data class MjResolvedAlternative(
    val alternative: MjAlternative,
    /** Pick + the real catalog app it resolved to, curated order kept. */
    val apps: List<Pair<MjAltPick, AppItem>>,
)

object MjAlternatives {

    // Shared pick sets (music entries all lead with MJ Music).
    private val mjMusic = MjAltPick(
        names = listOf("MJ Music"), packageName = "app.mjmusic.android",
        why = "From MJ — full songs, synced lyrics, no ads, free",
        featured = true,
    )
    private val kreate = MjAltPick(
        names = listOf("Kreate"), packageName = "me.knighthat.kreate",
        why = "Free streaming with downloads and lyrics",
    )
    private val bloomee = MjAltPick(
        names = listOf("Bloomee"), packageName = "ls.bloomee.musicplayer",
        why = "Ad-free music from several sources",
    )
    private val musicPicks = listOf(mjMusic, kreate, bloomee)

    private val signal = MjAltPick(
        names = listOf("Signal Android", "Signal"),
        packageName = "org.thoughtcrime.securesms",
        why = "Private messaging — a different network, invite your contacts",
    )
    private val molly = MjAltPick(
        names = listOf("Molly"), packageName = "im.molly.app",
        why = "Hardened Signal fork, same network as Signal",
    )
    private val nora = MjAltPick(
        names = listOf("Nora"), packageName = "jp.nonbili.nora",
        why = "Your account in a clean wrapper, ads blocked",
    )
    private val mastodon = MjAltPick(
        names = listOf("Mastodon"), packageName = "org.joinmastodon.android",
        why = "An open social network — different people, no ads",
    )

    /**
     * Curated order doubles as the Today "Alternatives" order: the daily
     * apps people reach for first come first.
     */
    val all: List<MjAlternative> = listOf(
        MjAlternative(
            "youtube", "YouTube",
            listOf("youtube", "you tube", "yt"),
            "Same videos, no ads",
            listOf(
                MjAltPick(listOf("NewPipe"), "org.schabi.newpipe",
                    "No ads, background play and downloads, no account"),
                MjAltPick(listOf("Libre Tube", "LibreTube"), "com.github.libretube",
                    "Subscriptions and playlists without a Google account"),
                MjAltPick(listOf("PipePipe"), "InfinityLoop1309.NewPipeEnhanced",
                    "SponsorBlock, live chat and more services"),
            ),
        ),
        MjAlternative(
            "spotify", "Spotify",
            listOf("spotify", "spotify premium"),
            "Full songs, free",
            musicPicks,
        ),
        MjAlternative(
            "youtube-music", "YouTube Music",
            listOf("youtube music", "yt music", "ytmusic"),
            "Full songs, free",
            musicPicks,
        ),
        MjAlternative(
            "apple-music", "Apple Music",
            listOf("apple music", "itunes"),
            "Full songs, free",
            listOf(mjMusic, kreate),
        ),
        MjAlternative(
            "deezer", "Deezer",
            listOf("deezer", "tidal", "amazon music"),
            "Full songs, free",
            musicPicks,
        ),
        MjAlternative(
            "instagram", "Instagram",
            listOf("instagram", "insta", "ig"),
            "Photos without the ads",
            listOf(
                MjAltPick(listOf("Pixelfed"), "com.pixelfed",
                    "Photo sharing with no ads or tracking — a different network"),
                nora,
            ),
        ),
        MjAlternative(
            "whatsapp", "WhatsApp",
            listOf("whatsapp", "whats app", "wa"),
            "Private by default",
            listOf(signal, molly),
        ),
        MjAlternative(
            "telegram", "Telegram",
            listOf("telegram", "tg"),
            "Same account, open clients",
            listOf(
                MjAltPick(listOf("Mercurygram"), "it.belloworld.mercurygram",
                    "FOSS-friendly Telegram client — same account and chats"),
                MjAltPick(listOf("OctoGram"), "it.octogram.android",
                    "Unofficial client with extra features — same account"),
                MjAltPick(listOf("Nagram"), "xyz.nextalone.nagram",
                    "Third-party client with tons of options — same account"),
            ),
        ),
        MjAlternative(
            "chrome", "Chrome",
            listOf("chrome", "google chrome", "microsoft edge", "edge", "opera", "samsung internet"),
            "Fast browsing, less tracking",
            listOf(
                MjAltPick(listOf("Cromite"), "org.cromite.cromite",
                    "Chromium with built-in ad blocking and privacy fixes"),
                MjAltPick(listOf("IronFox"), "org.ironfoxoss.ironfox",
                    "Firefox-based, tracking and telemetry removed"),
                MjAltPick(listOf("Brave nightly", "Brave"), "com.brave.browser",
                    "Chromium browser that blocks ads and trackers"),
            ),
        ),
        MjAlternative(
            "firefox", "Firefox",
            listOf("firefox", "mozilla firefox"),
            "Firefox, hardened",
            listOf(
                MjAltPick(listOf("IronFox"), "org.ironfoxoss.ironfox",
                    "Firefox fork with tracking and telemetry removed"),
                MjAltPick(listOf("Cromite"), "org.cromite.cromite",
                    "Chromium with built-in ad blocking"),
            ),
        ),
        MjAlternative(
            "gmail", "Gmail",
            listOf("gmail", "google mail", "outlook", "yahoo mail", "hotmail"),
            "Your inbox, open source",
            listOf(
                MjAltPick(listOf("Thunderbird Android", "Thunderbird"),
                    "net.thunderbird.android",
                    "Open-source email for your existing accounts"),
                MjAltPick(listOf("FairEmail"), "eu.faircode.email",
                    "Privacy-friendly email with lots of control"),
                MjAltPick(listOf("Tutanota", "Tuta Mail"), "de.tutao.tutanota",
                    "Encrypted email — needs a free Tuta account"),
            ),
        ),
        MjAlternative(
            "google-maps", "Google Maps",
            listOf("google maps", "maps", "waze", "apple maps"),
            "Navigation that works offline",
            listOf(
                MjAltPick(listOf("Organic Maps"), "apps.organicmaps",
                    "Offline maps and GPS, no tracking, no account"),
                MjAltPick(listOf("CoMaps"), "app.comaps",
                    "Community fork of Organic Maps, fully offline"),
            ),
        ),
        MjAlternative(
            "tiktok", "TikTok",
            listOf("tiktok", "tik tok"),
            "Short videos, open network",
            listOf(
                MjAltPick(listOf("Loops Videos", "Loops"), "com.pixelfed.loops",
                    "Short videos on an open network — different creators"),
                MjAltPick(listOf("Pixelfed"), "com.pixelfed",
                    "Photos and video with no ads or tracking"),
            ),
        ),
        MjAlternative(
            "x", "X",
            listOf("x", "twitter"),
            "Posts without the algorithm",
            listOf(
                mastodon,
                nora,
                MjAltPick(listOf("Skylib"), "dev.bg.skylib",
                    "A Bluesky client — another open network"),
            ),
        ),
        MjAlternative(
            "facebook", "Facebook",
            listOf("facebook", "fb"),
            "Social, minus the tracking",
            listOf(nora, mastodon),
        ),
        MjAlternative(
            "threads", "Threads",
            listOf("threads"),
            "Posts without the algorithm",
            listOf(mastodon, nora),
        ),
        MjAlternative(
            "messenger", "Messenger",
            listOf("messenger", "facebook messenger"),
            "Private by default",
            listOf(signal, molly),
        ),
        MjAlternative(
            "netflix", "Netflix",
            listOf("netflix", "disney+", "disney plus", "prime video", "hulu", "hbo max"),
            "Movies and shows, your way",
            listOf(
                MjAltPick(listOf("Jellyfin Android", "Jellyfin"), "org.jellyfin.mobile",
                    "Stream your own library — needs a Jellyfin server"),
                MjAltPick(listOf("CloudStream"), "com.lagradost.cloudstream3",
                    "Movies and shows through extensions you add"),
            ),
        ),
        MjAlternative(
            "google-photos", "Google Photos",
            listOf("google photos", "photos", "icloud photos"),
            "Your photos, encrypted",
            listOf(
                MjAltPick(listOf("Ente Photos"), "io.ente.photos.independent",
                    "End-to-end encrypted photo backup"),
                MjAltPick(listOf("Immich"), "app.alextran.immich",
                    "Self-hosted photo backup — needs your own server"),
            ),
        ),
        MjAlternative(
            "google-drive", "Google Drive",
            listOf("google drive", "drive", "dropbox", "onedrive", "icloud drive"),
            "Files under your control",
            listOf(
                MjAltPick(listOf("Nextcloud"), "com.nextcloud.client",
                    "Sync and share files from your own or a trusted server"),
            ),
        ),
        MjAlternative(
            "reddit", "Reddit",
            listOf("reddit"),
            "Reddit without the ads",
            listOf(
                MjAltPick(listOf("continuum"), "org.cygnusx1.continuum",
                    "Clean Reddit client, no ads — same account"),
                nora,
            ),
        ),
        MjAlternative(
            "passwords", "1Password",
            listOf("1password", "lastpass", "dashlane", "password manager"),
            "Passwords, open source",
            listOf(
                // Bitwarden comes from its official extra source (on by
                // default); resolve by name, its index name may vary.
                MjAltPick(listOf("Bitwarden", "Bitwarden Password Manager"), null,
                    "Syncing password manager with a free plan"),
                MjAltPick(listOf("KeePassDX"), "com.kunzisoft.keepass.libre",
                    "Offline vault in a single encrypted file"),
            ),
        ),
        MjAlternative(
            "authenticator", "Google Authenticator",
            listOf("google authenticator", "authenticator", "authy", "microsoft authenticator"),
            "2FA codes with backups",
            listOf(
                MjAltPick(listOf("Aegis Authenticator", "Aegis"),
                    "com.beemdevelopment.aegis",
                    "Encrypted 2FA vault with proper backups"),
            ),
        ),
        MjAlternative(
            "gboard", "Gboard",
            listOf("gboard", "google keyboard", "swiftkey", "keyboard"),
            "Typing that stays on your phone",
            listOf(
                MjAltPick(listOf("HeliBoard"), "helium314.keyboard",
                    "Offline keyboard — no internet permission at all"),
                MjAltPick(listOf("Florisboard", "FlorisBoard"),
                    "dev.patrickgold.florisboard",
                    "Customizable, privacy-respecting keyboard"),
            ),
        ),
        MjAlternative(
            "notes", "Google Keep",
            listOf("google keep", "keep notes", "notion", "evernote", "apple notes", "notes"),
            "Notes that are yours",
            listOf(
                MjAltPick(listOf("Quillpad"), "io.github.quillpad",
                    "Markdown notes and task lists, offline"),
                MjAltPick(listOf("Markor"), "net.gsantner.markor",
                    "Plain-text notes and to-dos, no account"),
            ),
        ),
        MjAlternative(
            "files", "Google Files",
            listOf("google files", "files by google", "file manager"),
            "A proper file manager",
            listOf(
                MjAltPick(listOf("Material Files"), "me.zhanghai.android.files",
                    "Open-source file manager with FTP/SMB support"),
            ),
        ),
        MjAlternative(
            "teamviewer", "TeamViewer",
            listOf("teamviewer", "anydesk"),
            "Remote desktop, open source",
            listOf(
                MjAltPick(listOf("RustDesk Android", "RustDesk"),
                    "com.carriez.flutter_hbb",
                    "Remote desktop you can self-host"),
            ),
        ),
    )

    /** Daily apps shown as tappable chips on the empty Search screen. */
    val popular: List<String> = listOf(
        "YouTube", "Spotify", "Instagram", "WhatsApp", "Chrome", "Gmail",
        "Google Maps", "TikTok", "Telegram", "Netflix",
    )

    // ------------------------------------------------------------ matching

    /** Lowercase, punctuation to spaces, collapsed: "YouTube Music!" -> "youtube music". */
    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
            .replace(Regex(" +"), " ")

    private fun compact(s: String): String = normalize(s).replace(" ", "")

    /** Queries too generic to mean one daily app ("google", "music", …). */
    private val generic = setOf(
        "google", "apple", "meta", "microsoft", "music", "video", "videos",
        "chat", "mail", "email", "app", "apps", "free", "you", "the",
    )

    /**
     * Best alternative for a search [query], or null. Exact alias wins, then
     * "alias + extra words" ("spotify premium"), then a typed prefix of an
     * alias ("instag"), then the alias inside the query, then a one-typo
     * match for longer names ("youtubee"). Single letters only match exactly
     * ("x"), and generic words never match on their own.
     */
    fun match(query: String): MjAlternative? {
        val q = normalize(query)
        if (q.isEmpty() || q in generic) return null
        val qc = q.replace(" ", "")
        var best: MjAlternative? = null
        var bestScore = 0
        var bestAliasLen = 0
        for (alt in all) {
            for (alias in alt.aliases) {
                val a = normalize(alias)
                val ac = a.replace(" ", "")
                val score = when {
                    q == a || qc == ac -> 100
                    qc.length < 3 -> 0 // "x"/"ig"/"wa" are exact-only above
                    q.startsWith("$a ") -> 90 // "youtube premium", "maps offline"
                    ac.startsWith(qc) && qc.length >= 3 -> 80 // typed prefix
                    " $a " in " $q " -> 70 // alias as whole words in the query
                    qc.length >= 6 && levenshtein(qc, ac) <= 1 -> 60
                    else -> 0
                }
                if (score > bestScore || (score == bestScore && score > 0 && ac.length > bestAliasLen)) {
                    best = alt; bestScore = score; bestAliasLen = ac.length
                }
            }
        }
        return best
    }

    private fun levenshtein(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 1) return 2
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) {
                val t = dp[j]
                dp[j] = minOf(
                    dp[j] + 1, dp[j - 1] + 1,
                    prev + if (a[i - 1] == b[j - 1]) 0 else 1,
                )
                prev = t
            }
        }
        return dp[b.length]
    }

    // ----------------------------------------------------------- resolving

    /**
     * Resolve one pick against the catalog [pool]. Exact catalog name first
     * (so "NewPipe" never resolves to a fork sharing its package), then exact
     * package, then a name-prefix match. Android apps only. Null when the
     * pick is not in the pool — the caller drops it instead of showing a
     * dead listing.
     */
    private fun resolvePick(pick: MjAltPick, pool: List<AppItem>): AppItem? {
        if (pick.featured) {
            return pool.firstOrNull { it.id == MjFeatured.music.id } ?: MjFeatured.music
        }
        val android = pool.filter { it.platform.equals(Platform.ANDROID, ignoreCase = true) }
        val wanted = pick.names.map { compact(it) }.toSet()
        android.filter { compact(it.name) in wanted }
            .maxByOrNull { it.downloadCount ?: 0L }?.let { return it }
        pick.packageName?.let { pkg ->
            android.filter { it.packageName.equals(pkg, ignoreCase = true) }
                .maxByOrNull { it.downloadCount ?: 0L }?.let { return it }
        }
        // Last resort: whole-word prefix ("Signal" -> "Signal Android").
        // Word-boundary only, so "Brave" can never resolve to BravePipe.
        val wantedWords = pick.names.map { normalize(it) }
        return android.filter { app ->
            val name = normalize(app.name)
            wantedWords.any {
                it.length >= 4 && (name.startsWith("$it ") || it.startsWith("$name "))
            }
        }.maxByOrNull { it.downloadCount ?: 0L }
    }

    /** Resolve [alt] against [pool]; null when no pick is in the catalog. */
    fun resolve(alt: MjAlternative, pool: List<AppItem>): MjResolvedAlternative? {
        val seen = mutableSetOf<String>()
        val apps = alt.picks.mapNotNull { pick ->
            resolvePick(pick, pool)?.takeIf { seen.add(it.id) }?.let { pick to it }
        }
        return if (apps.isEmpty()) null else MjResolvedAlternative(alt, apps)
    }

    /** The alternative card for a search [query], resolved, or null. */
    fun forQuery(query: String, pool: List<AppItem>): MjResolvedAlternative? =
        match(query)?.let { resolve(it, pool) }

    /** First [limit] alternatives that resolve, for the Today section. */
    fun today(pool: List<AppItem>, limit: Int = 10): List<MjResolvedAlternative> =
        all.asSequence().mapNotNull { resolve(it, pool) }.take(limit).toList()
}

// ------------------------------------------------------------------- UI

/**
 * "Instead of YouTube" card: kicker, tagline, then one row per resolved
 * pick (artwork, name, honest why, GET pill). Tapping a row opens the app.
 */
@Composable
fun MjAlternativeCard(
    vm: MainViewModel,
    resolved: MjResolvedAlternative,
    onOpen: (AppItem) -> Unit,
    modifier: Modifier = Modifier,
    maxPicks: Int = Int.MAX_VALUE,
) {
    val c = LocalMj.current
    val alt = resolved.alternative
    Column(
        modifier
            .shadow(8.dp, RoundedCornerShape(Mj.CardRadius),
                ambientColor = Color.Black.copy(alpha = .10f))
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .padding(horizontal = Mj.Space16, vertical = Mj.Space12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(MjIcons.Refresh, null, tint = Mj.Red, modifier = Modifier.size(Mj.IconSizeSmall))
            Spacer(Modifier.width(Mj.Space8))
            Text(
                "INSTEAD OF ${alt.dailyApp.uppercase()}",
                color = Mj.Red, fontSize = Mj.TextFootnote,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Mj.Space4))
        Text(
            alt.tagline, color = c.ink, fontSize = Mj.TextSubhead,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Mj.Space8))
        resolved.apps.take(maxPicks).forEach { (pick, app) ->
            Row(
                Modifier.fillMaxWidth()
                    .pressScale(label = "${app.name}, free alternative to ${alt.dailyApp}") {
                        onOpen(app)
                    }
                    .padding(vertical = Mj.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppArtwork(app, Mj.ArtSmall, decorative = true)
                Spacer(Modifier.width(Mj.Space12))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            app.name, color = c.ink, fontSize = Mj.TextBody,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (pick.featured) {
                            Spacer(Modifier.width(Mj.Space8))
                            Text(
                                "FROM MJ", color = Color.White,
                                fontSize = Mj.TextFootnote, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(Mj.RadiusXs))
                                    .background(Mj.Red)
                                    .padding(horizontal = Mj.Space8, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        pick.why, color = c.secondary, fontSize = Mj.TextCaption,
                        lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(Mj.Space8))
                GetPill(vm, app, compact = true)
            }
        }
    }
}

/**
 * Today "Alternatives" section: header plus a horizontal rail of compact
 * cards. Renders nothing when no alternative resolves against [pool].
 */
@Composable
fun MjAlternativesSection(
    vm: MainViewModel,
    pool: List<AppItem>,
    onOpen: (AppItem) -> Unit,
) {
    val resolved = remember(pool) { MjAlternatives.today(pool) }
    if (resolved.isEmpty()) return
    SectionHeader("Alternatives", "Free, open-source swaps for your daily apps")
    LazyRow(
        contentPadding = PaddingValues(horizontal = Mj.Margin),
        horizontalArrangement = Arrangement.spacedBy(Mj.Space12),
    ) {
        items(resolved, key = { "alt-${it.alternative.id}" }) { item ->
            MjAlternativeCard(vm, item, onOpen, Modifier.width(300.dp), maxPicks = 2)
        }
    }
}
