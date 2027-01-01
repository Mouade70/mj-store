package mj.store.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.orion.store.Lang
import com.orion.store.findActivity
import com.orion.store.data.Defaults
import com.orion.store.ui.MainViewModel
import java.io.File

/**
 * MJ Store Settings (v3.2.0) — a real official-app settings screen.
 * Every row writes the persisted engine settings and takes effect:
 * theme/dynamic color re-theme instantly, language uses the system
 * per-app language service, Wi-Fi/auto-update/install method are the
 * engine's own flags, sources toggle the extra catalogs, cache row
 * measures and clears the real cache directory.
 */
@Composable
fun MjSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = LocalMj.current
    val ctx = LocalContext.current
    val s = vm.s
    var cacheBytes by remember { mutableStateOf(dirSize(ctx.cacheDir)) }
    val layout = LocalMjLayout.current
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = layout.bottomPadding),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Mj.Space8, vertical = Mj.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(Mj.TouchTarget).pressScale(label = "Back", onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(Mj.ArtXs).clip(CircleShape).background(c.card)
                            .border(0.5.dp, c.hairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(MjIcons.ChevronBack, null, tint = c.ink, modifier = Modifier.size(Mj.IconSize)) }
                }
                Spacer(Modifier.width(Mj.Space8))
                Text("Settings", color = c.ink, fontSize = Mj.TextTitle, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() })
            }
        }
        item { SectionHeader("Appearance") }
        item {
            SettingsCard {
                ChoiceRow("Theme", listOf("light" to "Light", "dark" to "Dark", "system" to "System"), s.theme) {
                    vm.set { st -> st.copy(theme = it) }
                }
                HairlineDivider(Mj.Space16)
                ToggleRow("Dynamic color", "Material You colors from your wallpaper", s.materialYouEnabled) {
                    vm.set { st -> st.copy(materialYouEnabled = it) }
                }
                HairlineDivider(Mj.Space16)
                val lang = Lang.tag(ctx)
                ChoiceRow(
                    "Language",
                    listOf("" to "System", "en" to "English", "ar" to "العربية", "fr" to "Français"),
                    lang,
                ) { tag ->
                    Lang.set(ctx, tag)
                    vm.onLocaleChanged(tag)
                    ctx.findActivity()?.recreate()
                }
            }
        }
        item { SectionHeader("Downloads & Updates") }
        item {
            SettingsCard {
                ToggleRow("Wi-Fi only", "Downloads wait for Wi-Fi", s.wifiOnly) {
                    vm.set { st -> st.copy(wifiOnly = it) }
                }
                HairlineDivider(Mj.Space16)
                ToggleRow("Auto-update apps", "Update installed apps automatically", s.autoUpdateEnabled) {
                    vm.set { st -> st.copy(autoUpdateEnabled = it) }
                }
                HairlineDivider(Mj.Space16)
                ToggleRow("MJ Store beta channel", "OTA also offers pre-releases", s.storeBeta) {
                    vm.set { st -> st.copy(storeBeta = it) }
                    vm.checkMjUpdate(manual = true)
                }
                HairlineDivider(Mj.Space16)
                ChoiceRow(
                    "Install method",
                    listOf(
                        "system" to "System", "shizuku" to "Shizuku",
                        "dhizuku" to "Dhizuku", "root" to "Root", "adb" to "Wireless ADB",
                    ),
                    s.installerPreference,
                ) { method ->
                    vm.set {
                        it.copy(
                            installerPreference = method,
                            useShizuku = method == "shizuku",
                            useDhizuku = method == "dhizuku",
                            rootMode = method == "root",
                            directInstall = method == "adb",
                        )
                    }
                }
            }
        }
        item { SectionHeader("Notifications") }
        item {
            SettingsCard {
                ToggleRow(
                    "Notifications",
                    "Ready-to-install and update alerts (download progress always shows)",
                    s.mjNotifications,
                ) {
                    vm.set { st -> st.copy(mjNotifications = it) }
                }
            }
        }
        item { SectionHeader("Catalog Sources", "Extra app sources, merged and de-duplicated") }
        item {
            SettingsCard {
                SourceRow(vm, "guardian", "Guardian Project", "Privacy and security apps")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "microg", "microG", "microG Services and Companion")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "bitwarden", "Bitwarden", "Password manager · official build, no push sync")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "briar", "Briar", "Briar messenger and Mailbox · official builds")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "newpipe", "NewPipe", "Faster updates direct from Team NewPipe")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "molly", "Molly", "Hardened Signal fork (FOSS build)")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "kde", "KDE", "KDE apps · per-architecture builds, off by default")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "simplex", "SimpleX", "SimpleX Chat beta builds · off by default")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "izzy", "IzzyOnDroid", "Large index · loads on Wi-Fi best")
                HairlineDivider(Mj.Space16)
                SourceRow(vm, "fdroid", "F-Droid", "Thousands of free apps · very large index, Wi-Fi recommended")
                HairlineDivider(Mj.Space16)
                NavRow(
                    "Refresh catalog",
                    if (MjExtraApps.loading) "Reloading sources…" else "Reload every enabled source",
                ) { vm.loadApps(true); MjExtraApps.refresh(vm, force = true) }
            }
        }
        item { SectionHeader("Storage") }
        item {
            SettingsCard {
                NavRow("Clear cache", "Cache size: ${formatBytes(cacheBytes)}") {
                    ctx.cacheDir.deleteRecursively()
                    cacheBytes = dirSize(ctx.cacheDir)
                    vm.toast("Cache cleared")
                }
            }
        }
        item { SectionHeader("About") }
        item {
            SettingsCard {
                NavRow(
                    "Check for MJ Store update",
                    when {
                        vm.otaStatus == "checking" -> "Checking GitHub Releases…"
                        vm.otaRelease != null -> "Version ${vm.otaRelease!!.version} available — tap to update"
                        vm.otaStatus == "uptodate" -> "Version ${com.orion.store.BuildConfig.VERSION_NAME} · up to date"
                        vm.otaError.isNotEmpty() -> vm.otaError
                        else -> "Version ${com.orion.store.BuildConfig.VERSION_NAME}"
                    },
                ) {
                    if (vm.otaRelease != null) vm.startMjOta() else vm.checkMjUpdate(manual = true)
                }
                HairlineDivider(Mj.Space16)
                NavRow("Source code", "github.com/Mouade70/mj-store") {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Defaults.MJ_REPO_URL)))
                }
                HairlineDivider(Mj.Space16)
                NavRow("Report a problem", "Open an issue on GitHub") {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Defaults.MJ_ISSUES_URL)))
                }
            }
            Text(
                "MJ Store ${com.orion.store.BuildConfig.VERSION_NAME} · Free and open source under GPL-3.0. " +
                    "Typography: Inter (OFL) tuned to SF Pro metrics — Apple fonts can't ship in an Android APK.",
                color = c.secondary, fontSize = Mj.TextFootnote, lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = Mj.Margin).padding(top = Mj.Space12),
            )
        }
    }
}

@Composable
private fun SourceRow(vm: MainViewModel, id: String, title: String, subtitle: String) {
    val enabled = id in vm.s.mjSources
    val status = MjExtraApps.healthOf(id, enabled).label()
    ToggleRow(title, "$subtitle\n$status", enabled) { on ->
        vm.set { it.copy(mjSources = if (on) it.mjSources + id else it.mjSources - id) }
        MjExtraApps.refresh(vm, force = true)
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val c = LocalMj.current
    Column(
        Modifier.padding(horizontal = Mj.Margin)
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius)),
    ) { content() }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch) { onChange(it) }
            .padding(horizontal = Mj.Space16, vertical = Mj.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = Mj.TextBody)
            Text(subtitle, color = c.secondary, fontSize = Mj.TextCaption, lineHeight = 18.sp)
        }
        // Visual only: the row owns the switch semantics + 48dp target.
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Mj.Red,
                uncheckedThumbColor = Color.White, uncheckedTrackColor = c.cardAlt,
                uncheckedBorderColor = c.hairline,
            ),
        )
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
) {
    val c = LocalMj.current
    Column(Modifier.fillMaxWidth().padding(horizontal = Mj.Space16, vertical = Mj.Space12)) {
        Text(title, color = c.ink, fontSize = Mj.TextBody)
        Spacer(Modifier.height(Mj.Space8))
        Row(horizontalArrangement = Arrangement.spacedBy(Mj.Space8)) {
            options.forEach { (value, label) ->
                val sel = value == selected
                Box(
                    Modifier.height(Mj.TouchTarget)
                        .pressScale(label = "$title: $label", role = Role.RadioButton,
                            selected = sel) { onPick(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.clip(CircleShape).background(if (sel) c.pillBg else c.chipBg)
                            .padding(horizontal = Mj.Space16, vertical = Mj.Space8),
                    ) {
                        Text(
                            label, fontSize = Mj.TextCaption, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            color = if (sel) (if (c.dark) Color.Black else Color.White) else c.ink,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavRow(title: String, subtitle: String?, onClick: () -> Unit) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth()
            .pressScale(label = if (subtitle != null) "$title, $subtitle" else title, onClick = onClick)
            .padding(horizontal = Mj.Space16, vertical = Mj.Space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = Mj.TextBody)
            if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = Mj.TextCaption, lineHeight = 18.sp)
        }
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(Mj.IconSizeSmall))
    }
}

private fun dirSize(dir: File?): Long =
    dir?.walkBottomUp()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(bytes / 1e9)
    bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1e6)
    bytes >= 1_000 -> "%.0f KB".format(bytes / 1e3)
    else -> "$bytes B"
}
