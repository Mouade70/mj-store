package mj.store.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.orion.store.data.AppItem
import com.orion.store.data.normalizePackageName
import com.orion.store.ui.MainViewModel

@Composable
fun MjDetail(vm: MainViewModel, app: AppItem, onBack: () -> Unit, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    val ctx = LocalContext.current
    val pkg = normalizePackageName(app.packageName)
    val installed = app.id in vm.s.installedVersions || (pkg.isNotEmpty() && pkg in vm.installedPackagesMap)
    val favorite = app.id in vm.d.favorites
    var aboutExpanded by remember(app.id) { mutableStateOf(false) }
    val similar = remember(vm.d.apps, app.id) {
        vm.d.apps.filter { it.id != app.id && it.category == app.category }
            .sortedByDescending { it.downloadCount ?: 0L }.take(10)
    }
    Box(Modifier.fillMaxSize().background(c.canvas)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MjBottomPadding)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(horizontal = 16.dp).padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).shadow(8.dp, CircleShape).clip(CircleShape)
                            .background(c.glass).border(0.5.dp, c.glassBorder, CircleShape)
                            .pressScale(onBack),
                        contentAlignment = Alignment.Center,
                    ) { Icon(MjIcons.ChevronBack, "Back", tint = c.ink, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(40.dp).shadow(8.dp, CircleShape).clip(CircleShape)
                            .background(c.glass).border(0.5.dp, c.glassBorder, CircleShape)
                            .pressScale { vm.toggleFavorite(app.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (favorite) MjIcons.HeartFilled else MjIcons.Heart, "Favorite",
                            tint = if (favorite) Mj.Red else c.ink, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(40.dp).shadow(8.dp, CircleShape).clip(CircleShape)
                            .background(c.glass).border(0.5.dp, c.glassBorder, CircleShape)
                            .clickable {
                                val link = app.repoUrl ?: app.officialSite ?: ""
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "${app.name} — $link")
                                }
                                ctx.startActivity(Intent.createChooser(send, app.name))
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(MjIcons.Share, "Share", tint = c.ink, modifier = Modifier.size(20.dp)) }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppArtwork(app, 118.dp, 28.dp)
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.name, color = c.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(app.author, color = Mj.Blue, fontSize = 15.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(app.category, color = c.secondary, fontSize = 14.sp)
                        Spacer(Modifier.height(14.dp))
                        GetPill(vm, app)
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 24.dp)
                        .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                        .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatCell(
                        label = "STARS",
                        value = app.stars?.let { formatCount(it.toLong()) } ?: "—",
                    )
                    StatCell(
                        label = "DOWNLOADS",
                        value = app.downloadCount?.let { formatCount(it) } ?: "—",
                    )
                    StatCell(label = "VERSION", value = app.latestVersion.ifBlank { app.version })
                    StatCell(label = "SIZE", value = app.size.ifBlank { "—" })
                }
            }
            if (app.screenshots.isNotEmpty()) {
                item { SectionHeader("Preview") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Mj.Margin),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(app.screenshots.take(10)) { shot ->
                            AsyncImage(
                                shot, app.name,
                                Modifier.width(230.dp).height(410.dp)
                                    .clip(RoundedCornerShape(22.dp)).background(c.cardAlt)
                                    .border(0.5.dp, c.hairline, RoundedCornerShape(22.dp)),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
            }
            if (app.description.isNotBlank()) {
                item { SectionHeader("About") }
                item {
                    Column(Modifier.padding(horizontal = Mj.Margin)) {
                        Text(
                            app.description, color = c.ink, fontSize = 15.sp, lineHeight = 21.sp,
                            maxLines = if (aboutExpanded) Int.MAX_VALUE else 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (app.description.length > 220) {
                            Text(
                                if (aboutExpanded) "less" else "more",
                                color = Mj.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { aboutExpanded = !aboutExpanded }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
            item { SectionHeader("Information") }
            item {
                Column(
                    Modifier.padding(horizontal = Mj.Margin)
                        .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                        .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius)),
                ) {
                    InfoRow("Developer", app.author)
                    HairlineDivider(18.dp); InfoRow("Source", MjDiscovery.sourceLabel(app))
                    HairlineDivider(18.dp); InfoRow("Verification", "Signature checked at install; source is not a safety guarantee")
                    if (pkg.isNotEmpty()) { HairlineDivider(18.dp); InfoRow("Package", pkg) }
                    HairlineDivider(18.dp); InfoRow("Category", app.category)
                    HairlineDivider(18.dp); InfoRow("Version", app.latestVersion.ifBlank { app.version })
                    if (app.tags.isNotEmpty()) {
                        HairlineDivider(18.dp); InfoRow("Tags", app.tags.take(6).joinToString(", "))
                    }
                    app.repoUrl?.let { url ->
                        HairlineDivider(18.dp)
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                            }.padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Source repository", color = Mj.Blue, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Icon(MjIcons.External, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (installed) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 22.dp)
                            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
                            .clickable { vm.uninstall(app) }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MjIcons.Trash, null, tint = Mj.Red, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Uninstall", color = Mj.Red, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (similar.isNotEmpty()) {
                item { SectionHeader("You May Also Like") }
                items(similar.take(6)) { other ->
                    ChartRow(vm, null, other, onOpen)
                    HairlineDivider(92.dp)
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    val c = LocalMj.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = c.tertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(value, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalMj.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(label, color = c.secondary, fontSize = 15.sp, modifier = Modifier.width(120.dp))
        Text(value, color = c.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
    }
}
