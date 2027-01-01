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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    val layout = LocalMjLayout.current
    Box(Modifier.fillMaxSize().background(c.canvas)) {
        // Detail has no tab bar: bottom padding only clears the safe area.
        LazyColumn(Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = layout.detailBottomPadding)) {
            item {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                        .padding(horizontal = Mj.Space8).padding(top = Mj.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DetailIconButton("Back", onBack) {
                        Icon(MjIcons.ChevronBack, null, tint = c.ink, modifier = Modifier.size(Mj.IconSize))
                    }
                    Spacer(Modifier.weight(1f))
                    DetailIconButton(
                        if (favorite) "Remove ${app.name} from wishlist" else "Add ${app.name} to wishlist",
                        { vm.toggleFavorite(app.id) }, selected = favorite,
                    ) {
                        Icon(if (favorite) MjIcons.HeartFilled else MjIcons.Heart, null,
                            tint = if (favorite) Mj.Red else c.ink, modifier = Modifier.size(Mj.IconSize))
                    }
                    DetailIconButton("Share ${app.name}", {
                        val link = app.repoUrl ?: app.officialSite ?: ""
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${app.name} — $link")
                        }
                        ctx.startActivity(Intent.createChooser(send, app.name))
                    }) {
                        Icon(MjIcons.Share, null, tint = c.ink, modifier = Modifier.size(Mj.IconSize))
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = Mj.Space16),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppArtwork(app, Mj.ArtDetail, Mj.RadiusSheet)
                    Spacer(Modifier.width(Mj.Space16))
                    Column(Modifier.weight(1f)) {
                        Text(app.name, color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold,
                            lineHeight = 28.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() })
                        Spacer(Modifier.height(Mj.Space4))
                        Text(app.author, color = Mj.Blue, fontSize = Mj.TextBody, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(app.category, color = c.secondary, fontSize = Mj.TextBody)
                        Spacer(Modifier.height(Mj.Space8))
                        GetPill(vm, app)
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = Mj.Space24)
                        .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                        .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
                        .padding(vertical = Mj.Space16),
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
                        horizontalArrangement = Arrangement.spacedBy(Mj.Space12),
                    ) {
                        items(app.screenshots.take(10), key = { it }) { shot ->
                            ScreenshotArtwork(app, shot)
                        }
                    }
                }
            }
            if (app.description.isNotBlank()) {
                item { SectionHeader("About") }
                item {
                    Column(Modifier.padding(horizontal = Mj.Margin)) {
                        Text(
                            app.description, color = c.ink, fontSize = Mj.TextBody, lineHeight = 21.sp,
                            maxLines = if (aboutExpanded) Int.MAX_VALUE else 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (app.description.length > 220) {
                            Box(
                                Modifier.height(Mj.TouchTarget)
                                    .pressScale(
                                        label = if (aboutExpanded) "Show less about ${app.name}"
                                                else "Show more about ${app.name}",
                                    ) { aboutExpanded = !aboutExpanded }
                                    .padding(end = Mj.Space16),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    if (aboutExpanded) "less" else "more",
                                    color = Mj.Blue, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold,
                                )
                            }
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
                    HairlineDivider(Mj.Space16); InfoRow("Source", MjDiscovery.sourceLabel(app))
                    HairlineDivider(Mj.Space16); InfoRow("Verification", "Signature checked at install; source is not a safety guarantee")
                    if (pkg.isNotEmpty()) { HairlineDivider(Mj.Space16); InfoRow("Package", pkg) }
                    HairlineDivider(Mj.Space16); InfoRow("Category", app.category)
                    HairlineDivider(Mj.Space16); InfoRow("Version", app.latestVersion.ifBlank { app.version })
                    if (app.tags.isNotEmpty()) {
                        HairlineDivider(Mj.Space16); InfoRow("Tags", app.tags.take(6).joinToString(", "))
                    }
                    app.repoUrl?.let { url ->
                        HairlineDivider(Mj.Space16)
                        Row(
                            Modifier.fillMaxWidth()
                                .pressScale(label = "Open source repository of ${app.name}") {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                }
                                .padding(horizontal = Mj.Space16, vertical = Mj.Space12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Source repository", color = Mj.Blue, fontSize = Mj.TextBody, modifier = Modifier.weight(1f))
                            Icon(MjIcons.External, null, tint = c.tertiary, modifier = Modifier.size(Mj.IconSizeSmall))
                        }
                    }
                }
            }
            if (installed) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = Mj.Space24)
                            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
                            .pressScale(label = "Uninstall ${app.name}") { vm.uninstall(app) }
                            .padding(horizontal = Mj.Space16, vertical = Mj.Space16),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MjIcons.Trash, null, tint = Mj.Red, modifier = Modifier.size(Mj.IconSize))
                        Spacer(Modifier.width(Mj.Space12))
                        Text("Uninstall", color = Mj.Red, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (similar.isNotEmpty()) {
                item { SectionHeader("You May Also Like") }
                if (layout.compact) {
                    items(similar.take(6), key = { it.id }) { other ->
                        ChartRow(vm, null, other, onOpen)
                        HairlineDivider(92.dp)
                    }
                } else {
                    mjGridItems(similar.take(6), layout.columns, key = { it.id }) { other ->
                        ChartRow(vm, null, other, onOpen, horizontalPadding = Mj.Space4)
                    }
                }
            }
        }
    }
}

/**
 * Detail screenshot: same never-blank treatment as [AppArtwork] — shimmer + initial under
 * the image while loading, initial kept on error. Uses the optimized URL the catalog
 * prefetch warms into the disk cache (h=1152), not the raw original, so it paints from
 * disk and never downloads a full-size screenshot for a 216dp card.
 */
@Composable
private fun ScreenshotArtwork(app: AppItem, shot: String) {
    val c = LocalMj.current
    val ctx = LocalContext.current
    var state by remember(shot) { mutableStateOf(0) } // 0 loading, 1 success, 2 error
    val request = remember(shot) {
        coil3.request.ImageRequest.Builder(ctx)
            .data(com.orion.store.data.optimizedImageUrl(shot, null, 1152))
            .size(648, 1152) // crossfade comes from the ImageLoader (180ms, off in Lite)
            .build()
    }
    Box(
        Modifier.width(Mj.ScreenshotWidth).height(Mj.ScreenshotHeight)
            .clip(RoundedCornerShape(Mj.RadiusL)).background(c.cardAlt)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.RadiusL)),
        contentAlignment = Alignment.Center,
    ) {
        if (state != 1) MjArtworkPlaceholder(app.name, 44.sp, shimmer = state == 0)
        AsyncImage(
            model = request,
            contentDescription = "Screenshot of ${app.name}",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onLoading = { state = 0 },
            onSuccess = { state = 1 },
            onError = { state = 2 },
        )
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    val c = LocalMj.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(label, color = c.tertiary, fontSize = Mj.TextFootnote, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Mj.Space4))
        Text(value, color = c.ink, fontSize = Mj.TextSubhead, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Mj.Space16, vertical = Mj.Space12)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, color = c.secondary, fontSize = Mj.TextBody, modifier = Modifier.width(120.dp))
        Text(value, color = c.ink, fontSize = Mj.TextBody, modifier = Modifier.weight(1f))
    }
}

/** 48dp hit area around a 40dp glass circle (detail chrome). */
@Composable
private fun DetailIconButton(
    label: String, onClick: () -> Unit, selected: Boolean? = null,
    icon: @Composable () -> Unit,
) {
    val c = LocalMj.current
    Box(
        Modifier.size(Mj.TouchTarget)
            .pressScale(label = label, role = Role.Button, selected = selected, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(Mj.ArtXs).shadow(8.dp, CircleShape).clip(CircleShape)
                .background(c.glass).border(0.5.dp, c.glassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) { icon() }
    }
}
