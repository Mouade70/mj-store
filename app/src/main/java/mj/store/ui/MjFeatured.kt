package mj.store.ui

import com.orion.store.data.AppItem
import com.orion.store.data.Platform

/**
 * MJ's own apps, featured inside MJ Store with MJ identity.
 * MJ Music release asset verified live 2027-01-01:
 * v5.8.1 APK, 4,150,588 bytes, application/vnd.android.package-archive.
 */
object MjFeatured {
    val music = AppItem(
        id = "mj-music",
        name = "MJ Music",
        description = "Full songs, word-by-word synced lyrics, official artwork, widgets and a Dynamic Island. " +
            "MJ Music is Mouade's own music app: nine languages, in-app downloads, collaborative playlists " +
            "and an Apple Music-style player, free with no ads.",
        icon = "https://mj-music-download.vercel.app/icons/icon-512.png",
        version = "5.8.1",
        latestVersion = "5.8.1",
        downloadUrl = "https://github.com/Mouade70/mj-music/releases/download/v5.8.1/mj-music-5.8.1.apk",
        repoUrl = "https://github.com/Mouade70/mj-music",
        githubRepo = "Mouade70/mj-music",
        packageName = "app.mjmusic.android",
        category = "Music",
        tags = listOf("music", "lyrics", "mj"),
        platform = Platform.ANDROID,
        size = "4.1 MB",
        author = "MJ",
        screenshots = listOf(
            "https://mj-music-download.vercel.app/screenshots/real-player.jpg",
            "https://mj-music-download.vercel.app/screenshots/real-home.jpg",
            "https://mj-music-download.vercel.app/screenshots/real-artist.jpg",
            "https://mj-music-download.vercel.app/screenshots/real-island.jpg",
        ),
        officialSite = "https://mj-music-download.vercel.app/",
    )

    val all: List<AppItem> = listOf(music)
}
