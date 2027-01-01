package mj.store.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.orion.store.data.AppItem
import com.orion.store.data.Defaults
import com.orion.store.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- Today

@Composable
fun TodayScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    CatalogState(vm) { apps ->
        val c = LocalMj.current
        val featured = remember(apps) {
            apps.filter { it.screenshots.isNotEmpty() }
                .sortedByDescending { (it.stars ?: 0).toLong() + (it.downloadCount ?: 0) / 100 }
                .take(8).ifEmpty { apps.take(8) }
        }
        val trending = remember(apps) {
            apps.sortedByDescending { it.downloadCount ?: 0L }.take(10)
        }
        val fresh = remember(apps) { apps.takeLast(30).reversed().take(10) }
        val date = remember {
            SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item { LargeTitle("Today", kicker = date) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Mj.Margin, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(listOf(MjFeatured.music) + featured, key = { it.id }) { app -> HeroCard(vm, app, onOpen) }
                }
            }
            item { SectionHeader("From MJ", "Made by Mouade") }
            items(MjFeatured.all, key = { "mj-${it.id}" }) { app -> ChartRow(vm, null, app, onOpen) }
            item { SectionHeader("Trending Now", "Most downloaded in the catalog") }
            itemsIndexed(trending, key = { _, a -> "t-${a.id}" }) { i, app ->
                ChartRow(vm, i + 1, app, onOpen)
                if (i < trending.lastIndex) HairlineDivider()
            }
            item { SectionHeader("Fresh Finds", "Recently added to the catalog") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Mj.Margin),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(fresh, key = { "f-${it.id}" }) { app -> SmallCard(vm, app, onOpen) }
                }
            }
            item {
                Column(Modifier.padding(horizontal = Mj.Margin).padding(top = 30.dp)) {
                    Text("${apps.size} apps in the catalog", color = c.secondary, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun HeroCard(vm: MainViewModel, app: AppItem, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    val shot = app.screenshots.firstOrNull()
    Column(
        Modifier.width(300.dp)
            .shadow(14.dp, RoundedCornerShape(Mj.CardRadius), ambientColor = Color.Black.copy(alpha = .14f))
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .clickable { onOpen(app) },
    ) {
        Box(Modifier.fillMaxWidth().height(300.dp).background(c.cardAlt)) {
            if (shot != null) {
                AsyncImage(shot, app.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AppArtwork(app, 120.dp, 28.dp) }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = .55f)),
                        startY = 320f,
                    )
                )
            )
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Text(app.category.uppercase(), color = Color.White.copy(alpha = .8f),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(app.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 30.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppArtwork(app, 48.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.description.ifBlank { app.category }, color = c.secondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GetPill(vm, app, compact = true)
        }
    }
}

@Composable
private fun SmallCard(vm: MainViewModel, app: AppItem, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(20.dp)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(20.dp))
            .clickable { onOpen(app) }.padding(14.dp),
    ) {
        AppArtwork(app, 62.dp, 16.dp)
        Spacer(Modifier.height(10.dp))
        Text(app.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(app.category, color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        GetPill(vm, app, compact = true)
    }
}

// ---------------------------------------------------------------- Apps / Games

@Composable
fun AppsScreen(vm: MainViewModel, gamesOnly: Boolean, onOpen: (AppItem) -> Unit) {
    CatalogState(vm) { all ->
        val c = LocalMj.current
        val pool = remember(all, gamesOnly) {
            if (!gamesOnly) all else all.filter {
                it.category.contains("game", true) || it.tags.any { t -> t.contains("game", true) }
            }.ifEmpty { all }
        }
        val categories = remember(pool) {
            pool.groupingBy { it.category }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key }.take(14)
        }
        var category by remember(gamesOnly) { mutableStateOf<String?>(null) }
        val shown = remember(pool, category) {
            val base = if (category == null) pool else pool.filter { it.category == category }
            base.sortedByDescending { (it.downloadCount ?: 0L) + (it.stars ?: 0) * 100L }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item { LargeTitle(if (gamesOnly) "Games" else "Apps") }
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState())
                        .padding(horizontal = Mj.Margin, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryChip("All", category == null) { category = null }
                    categories.forEach { cat ->
                        CategoryChip(cat, category == cat) { category = cat }
                    }
                }
            }
            item {
                SectionHeader(
                    if (category == null) "Top Charts" else category!!,
                    "${shown.size} apps",
                )
            }
            itemsIndexed(shown.take(100), key = { _, a -> a.id }) { i, app ->
                ChartRow(vm, i + 1, app, onOpen)
                if (i < minOf(shown.size, 100) - 1) HairlineDivider()
            }
            if (shown.isEmpty()) {
                item {
                    Text("Nothing in this category yet.", color = c.secondary, fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = Mj.Margin, vertical = 20.dp))
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMj.current
    Box(
        Modifier.clip(CircleShape)
            .background(if (selected) c.pillBg else c.chipBg)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, color = if (selected) (if (c.dark) Color.Black else Color.White) else c.ink,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- Search

@Composable
fun SearchScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    CatalogState(vm) { apps ->
        val c = LocalMj.current
        var query by remember { mutableStateOf("") }
        val results = remember(apps, query) {
            val pool = MjFeatured.all + apps
            val q = query.trim().lowercase()
            if (q.isEmpty()) emptyList() else pool.filter {
                it.name.lowercase().contains(q) || it.category.lowercase().contains(q) ||
                    it.author.lowercase().contains(q) || it.tags.any { t -> t.lowercase().contains(q) }
            }.sortedByDescending { it.downloadCount ?: 0L }.take(60)
        }
        val trending = remember(apps) {
            apps.sortedByDescending { it.stars ?: 0 }.take(8)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item { LargeTitle("Search") }
            item {
                Row(
                    Modifier.padding(horizontal = Mj.Margin, vertical = 8.dp)
                        .clip(RoundedCornerShape(16.dp)).background(c.glass)
                        .border(0.5.dp, c.glassBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MjIcons.Search, null, tint = c.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("Apps, games, categories…", color = c.tertiary, fontSize = 16.sp)
                        }
                        BasicTextField(
                            value = query, onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.ink, fontSize = 16.sp),
                            cursorBrush = SolidColor(Mj.Red),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(MjIcons.Close, "Clear", tint = c.secondary,
                            modifier = Modifier.size(20.dp).clickable { query = "" })
                    }
                }
            }
            if (query.isBlank()) {
                item { SectionHeader("Trending Searches") }
                items(trending, key = { "s-${it.id}" }) { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { query = app.name }
                            .padding(horizontal = Mj.Margin, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MjIcons.Search, null, tint = Mj.Red, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(app.name, color = c.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HairlineDivider(56.dp)
                }
            } else if (results.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = Mj.Margin, vertical = 28.dp)) {
                        Text("No results for \"$query\"", color = c.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Try another name or category.", color = c.secondary, fontSize = 14.sp)
                    }
                }
            } else {
                item { SectionHeader("${results.size} Results") }
                itemsIndexed(results, key = { _, a -> a.id }) { i, app ->
                    ChartRow(vm, null, app, onOpen)
                    if (i < results.lastIndex) HairlineDivider(92.dp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Library

@Composable
fun LibraryScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    val ctx = LocalContext.current
    val updates = vm.libraryUpdates
    val installed = remember(vm.d.apps, vm.s.installedVersions) {
        vm.d.apps.filter { it.id in vm.s.installedVersions }
    }
    val favorites = remember(vm.d.apps, vm.d.favorites) {
        vm.d.apps.filter { it.id in vm.d.favorites }
    }
    val downloading = remember(vm.d.apps, vm.d.activeDownloads) {
        vm.d.apps.filter { it.id in vm.d.activeDownloads }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            LargeTitle("Library", trailing = {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Mj.Red),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("MJ", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            })
        }
        if (downloading.isNotEmpty()) {
            item { SectionHeader("Downloading") }
            items(downloading, key = { "dl-${it.id}" }) { app -> ChartRow(vm, null, app, onOpen) }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 26.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Updates", color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (updates.isNotEmpty()) {
                    Text("Update All", color = Mj.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { vm.updateAllNow(updates) }.padding(6.dp))
                }
            }
        }
        if (updates.isEmpty()) {
            item {
                Text("All your apps are up to date.", color = c.secondary, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = Mj.Margin, vertical = 6.dp))
            }
        } else {
            itemsIndexed(updates, key = { _, a -> "u-${a.id}" }) { i, app ->
                ChartRow(vm, null, app, onOpen)
                if (i < updates.lastIndex) HairlineDivider(92.dp)
            }
        }
        if (favorites.isNotEmpty()) {
            item { SectionHeader("Favorites") }
            itemsIndexed(favorites, key = { _, a -> "fav-${a.id}" }) { i, app ->
                ChartRow(vm, null, app, onOpen)
                if (i < favorites.lastIndex) HairlineDivider(92.dp)
            }
        }
        if (installed.isNotEmpty()) {
            item { SectionHeader("Installed", "${installed.size} apps from MJ Store") }
            itemsIndexed(installed, key = { _, a -> "in-${a.id}" }) { i, app ->
                ChartRow(vm, null, app, onOpen)
                if (i < installed.lastIndex) HairlineDivider(92.dp)
            }
        }
        item { SectionHeader("MJ Store") }
        item {
            Column(
                Modifier.padding(horizontal = Mj.Margin)
                    .clip(RoundedCornerShape(20.dp)).background(c.card)
                    .border(0.5.dp, c.hairline, RoundedCornerShape(20.dp)),
            ) {
                SettingsRow("Appearance", themeLabel(vm.s.theme)) {
                    val next = when (vm.s.theme) { "light" -> "dark"; "dark" -> "system"; else -> "light" }
                    vm.set { it.copy(theme = next) }
                }
                HairlineDivider(20.dp)
                SettingsRow("Check for MJ Store update", "Version ${com.orion.store.BuildConfig.VERSION_NAME}") {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Defaults.MJ_REPO_URL + "/releases")))
                }
                HairlineDivider(20.dp)
                SettingsRow("Refresh catalog", null) { vm.loadApps(true) }
                HairlineDivider(20.dp)
                SettingsRow("Source code", "github.com/Mouade70/mj-store") {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Defaults.MJ_REPO_URL)))
                }
            }
            Text(
                "MJ Store is free and open source under GPL-3.0. Catalog data comes from the public Orion-Data feed; the store engine keeps its original attribution in the source code.",
                color = c.secondary, fontSize = 12.sp, lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = Mj.Margin).padding(top = 14.dp),
            )
        }
    }
}

private fun themeLabel(theme: String) = when (theme) {
    "dark" -> "Dark"; "system" -> "System"; else -> "Light"
}

@Composable
private fun SettingsRow(title: String, subtitle: String?, onClick: () -> Unit) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = 13.sp)
        }
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
    }
}
