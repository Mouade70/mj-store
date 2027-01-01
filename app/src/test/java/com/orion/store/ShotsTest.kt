package com.orion.store

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.allowHardware
import coil3.imageDecoderEnabled
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.orion.store.data.AppItem
import com.orion.store.ui.MainViewModel
import com.orion.store.ui.Store
import mj.store.ui.MjFeatured
import mj.store.ui.MjRoot
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** MJ Store v2 visual harness: renders the new UI with seeded catalog data, writes PNGs to app/build/shots. `-Pshots=all` */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val want = System.getProperty("orion.shots").orEmpty()

    private fun pump(ms: Long) = repeat((ms / 50).toInt()) {
        Thread.sleep(25); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); rule.mainClock.advanceTimeBy(50)
    }

    private fun seedApps(): List<AppItem> {
        val names = listOf(
            "Signal" to "Communication", "Firefox" to "Browser", "VLC" to "Video",
            "Telegram" to "Communication", "Spotify" to "Music", "AnkiDroid" to "Education",
            "OpenStreetMap" to "Maps", "Kodi" to "Video", "Termux" to "Tools",
            "NewPipe" to "Video", "Bitwarden" to "Security", "KeePassDX" to "Security",
        )
        return names.mapIndexed { i, (name, cat) ->
            AppItem(
                id = "seed-$i", name = name, category = cat, author = "Open Source",
                description = "$name for Android.", version = "1.${i}.0", latestVersion = "1.${i}.0",
                downloadUrl = "https://example.com/$i.apk", packageName = "org.example.$i",
                stars = 50000 - i * 3000, downloadCount = 2_000_000L - i * 120_000L,
                size = "${12 + i} MB",
                screenshots = MjFeatured.music.screenshots,
            )
        }
    }

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Test fun mjShots() {
        assumeTrue(want.isNotBlank())
        java.io.File("build/shots").mkdirs()
        SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).allowHardware(false).imageDecoderEnabled(false).build() }
        Store.init(ApplicationProvider.getApplicationContext())
        val vm = MainViewModel(ApplicationProvider.getApplicationContext())
        vm.set { it.copy(theme = System.getProperty("orion.theme") ?: "light", seenNativeWelcome = true) }
        Store.data.update { it.copy(apps = seedApps()) }
        vm.loading = false
        rule.mainClock.autoAdvance = false
        rule.setContent { MjRoot(vm) }
        pump(3000)
        val opts = RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = .5))
        fun cap(name: String) { pump(2500); captureScreenRoboImage("build/shots/mj-$name.png", roborazziOptions = opts) }
        cap("today")
        rule.onNodeWithText("Apps").performClick(); cap("apps")
        rule.onNodeWithText("Search").performClick(); cap("search")
        rule.onNodeWithText("Library").performClick(); cap("library")
        rule.onNodeWithText("Today").performClick(); pump(1500)
        vm.selectedApp = MjFeatured.music; cap("detail-music")
    }
}
