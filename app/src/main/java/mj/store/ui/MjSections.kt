package mj.store.ui

import androidx.compose.ui.graphics.Color
import com.orion.store.data.AppItem
import com.orion.store.data.Platform
import com.orion.store.data.canonicalCategory

/**
 * MJ Store sections (v2.1.0) — many organized divisions, MJ identity,
 * mapped onto real catalog data only. A section with no matching apps is
 * hidden by the UI; nothing here invents listings.
 *
 * Mapping (verified against the live catalog 2027-01-01, 2,491 entries):
 * Android 2,150 · TV 51 · Media 280 · Music 233 · Customization 111 ·
 * Development 56 · Games 54 · Anime 48 · Education 46 · Health 45 ·
 * Browsers 35 · Privacy 94 · Social 85 · Reading 80 · Productivity 217 ·
 * Utility 763. "Movies" is the Media subset whose name/description is
 * about film/video (141 apps), using the same keyword rule the engine's
 * category filter already applies.
 */
data class MjSection(
    val id: String,
    val title: String,
    val subtitle: String,
    val accent: Color,
    val match: (AppItem) -> Boolean,
)

private val MOVIE_WORDS = listOf(
    "movie", "movies", "film", "cinema", "video", "videos",
    "watch", "netflix", "twitch", "youtube", "streamflix",
)

private fun isMovie(app: AppItem): Boolean {
    if (canonicalCategory(app.category) != "Media") return false
    val hay = " ${app.name} ${app.description} ".lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ")
    return MOVIE_WORDS.any { " $it " in hay }
}

private fun category(name: String): (AppItem) -> Boolean =
    { canonicalCategory(it.category) == name }

object MjSections {
    val Movies = MjSection("movies", "Movies & Video", "Films, series and players",
        Color(0xFFE31B23)) { isMovie(it) }
    val Music = MjSection("music", "Music & Audio", "Players, lyrics and sound",
        Color(0xFFF02A30), category("Music"))
    val Developer = MjSection("developer", "Developer Tools", "Build, debug and ship",
        Color(0xFFF59E0B), category("Development"))
    val Customization = MjSection("customization", "Customize Your Phone",
        "Launchers, icons and themes", Color(0xFF0EA5A4), category("Customization"))
    val Tv = MjSection("tv", "TV Apps", "Made for the big screen",
        Color(0xFF0071E3)) { it.platform.equals(Platform.TV, ignoreCase = true) }
    val Games = MjSection("games", "Games", "Play something new",
        Color(0xFF30B04A), category("Games"))
    val Anime = MjSection("anime", "Anime", "Watch and read",
        Color(0xFFF97316), category("Anime"))
    val Privacy = MjSection("privacy", "Privacy & Security", "Stay in control",
        Color(0xFF14B8A6), category("Privacy"))
    val Social = MjSection("social", "Social", "People and communities",
        Color(0xFF3B82F6), category("Social"))
    val Reading = MjSection("reading", "Reading", "Books, manga and news",
        Color(0xFF22C55E), category("Reading"))
    val Productivity = MjSection("productivity", "Productivity", "Get things done",
        Color(0xFF06B6D4), category("Productivity"))
    val Education = MjSection("education", "Education", "Learn something",
        Color(0xFF0EA5E9), category("Education"))
    val Health = MjSection("health", "Health & Fitness", "Body and mind",
        Color(0xFF34C759), category("Health"))
    val Browsers = MjSection("browsers", "Browsers", "The open web",
        Color(0xFF0071E3), category("Browsers"))
    val Media = MjSection("media", "Media", "Photo, video and more",
        Color(0xFFFB923C), category("Media"))
    val Utility = MjSection("utility", "Utilities", "Everyday tools",
        Color(0xFF8E8E93), category("Utility"))

    /** Home order: editorial first, then every real division. */
    val home = listOf(
        Movies, Music, Developer, Customization, Tv, Games, Anime,
        Privacy, Social, Reading, Productivity, Education, Health,
        Browsers, Media, Utility,
    )

    /** Browse chips on Apps (TV lives on its own tab). */
    val browse = listOf(
        Movies, Music, Developer, Customization, Games, Anime, Privacy,
        Social, Reading, Productivity, Education, Health, Browsers, Media, Utility,
    )

    fun appsIn(section: MjSection, pool: List<AppItem>): List<AppItem> =
        pool.filter(section.match)
            .sortedByDescending { (it.downloadCount ?: 0L) + (it.stars ?: 0) * 100L }

    fun accentFor(app: AppItem): Color =
        home.firstOrNull { it.id != "tv" && it.match(app) }?.accent ?: Mj.Red
}
