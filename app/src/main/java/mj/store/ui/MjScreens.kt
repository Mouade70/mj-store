package mj.store.ui

import android.content.Intent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.orion.store.data.Platform
import com.orion.store.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

// ---------------------------------------------------------------- Today

@Composable
fun TodayScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    CatalogStateAll(vm) { all ->
        val c = LocalMj.current
        val apps = remember(all) { all.filter { it.platform.equals(Platform.ANDROID, true) } }
        val featured = remember(apps) {
            apps.sortedByDescending { (it.stars ?: 0).toLong() + (it.downloadCount ?: 0) / 100 }
                .take(6)
        }
        val trending = remember(apps, featured) { val seen = featured.map { it.id }.toSet(); apps.filter { it.id !in seen }.sortedByDescending { it.downloadCount ?: 0L }.take(10) }
        val fresh = remember(apps) { apps.takeLast(30).reversed().take(12) }
        val sections = remember(all) {
            MjSections.home.map { it to MjSections.appsIn(it, all).take(12) }
                .filter { it.second.isNotEmpty() }
        }
        val date = remember { SimpleDateFormat("EEEE · d MMM", Locale.getDefault()).format(Date()) }
        val listState = rememberLazyListState()
        val collapse by remember {
            derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / 140f).coerceIn(0f, 1f)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(bottom = MjBottomPadding),
        ) {
            item(key = "title") { LargeTitle("Today", kicker = date, collapse = collapse) }
            item(key = "hero") {
                HeroPager(vm, listOf(MjFeatured.music) + featured, onOpen)
            }
            item(key = "from-mj-h") { SectionHeader("From MJ", "Made by Mouade") }
            items(MjFeatured.all, key = { "mj-${it.id}" }) { app ->
                Box(Modifier.animateItem()) { ChartRow(vm, null, app, onOpen) }
            }
            item(key = "trending-h") { SectionHeader("Trending Now", "Most downloaded in the catalog") }
            itemsIndexed(trending, key = { _, a -> "t-${a.id}" }) { i, app ->
                Box(Modifier.animateItem()) {
                    Column {
                        ChartRow(vm, i + 1, app, onOpen)
                        if (i < trending.lastIndex) HairlineDivider()
                    }
                }
            }
            // Every organized division, real catalog apps only, empty ones hidden.
            sections.forEach { (section, sectionApps) ->
                item(key = "sec-${section.id}") {
                    SectionHeader(section.title, "${section.subtitle} · ${sectionApps.size}+ apps")
                }
                item(key = "secrow-${section.id}") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Mj.Margin),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(sectionApps, key = { "${section.id}-${it.id}" }) { app ->
                            SmallCard(vm, app, section.accent, onOpen)
                        }
                    }
                }
            }
            item(key = "fresh-h") { SectionHeader("Fresh Finds", "Recently added to the catalog") }
            item(key = "fresh") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Mj.Margin),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(fresh, key = { "f-${it.id}" }) { app -> SmallCard(vm, app, MjSections.accentFor(app), onOpen) }
                }
            }
            item(key = "count") {
                Text(
                    "${apps.size} Android apps · ${all.count { it.platform.equals(Platform.TV, true) }} TV apps",
                    color = c.secondary, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = Mj.Margin).padding(top = 30.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroPager(vm: MainViewModel, hero: List<AppItem>, onOpen: (AppItem) -> Unit) {
    val pager = rememberPagerState(pageCount = { hero.size })
    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = Mj.Margin),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue
            Box(
                Modifier.graphicsLayer {
                    val scale = 1f - 0.045f * offset.coerceIn(0f, 1f)
                    scaleX = scale; scaleY = scale
                    alpha = 1f - 0.35f * offset.coerceIn(0f, 1f)
                },
            ) { HeroCard(vm, hero[page], onOpen) }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            hero.indices.forEach { i ->
                val selected = pager.currentPage == i
                val dot by animateColorAsState(
                    if (selected) Mj.Red else LocalMj.current.tertiary, label = "dot",
                )
                Box(
                    Modifier.padding(horizontal = 3.dp)
                        .size(width = if (selected) 18.dp else 7.dp, height = 7.dp)
                        .clip(CircleShape).background(dot),
                )
            }
        }
    }
}

@Composable
private fun HeroCard(vm: MainViewModel, app: AppItem, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    val accent = MjSections.accentFor(app)
    val isMj = app.id == MjFeatured.music.id
    // v3.1.0: artwork-only hero, title BELOW the image. The MJ Music player
    // screenshot carried its own text that collided with FROM MJ / the title
    // (screenshot bug), so no screenshot and no text overlay in the hero.
    Column(
        Modifier.fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(Mj.CardRadius), ambientColor = Color.Black.copy(alpha = .16f))
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale { onOpen(app) },
    ) {
        Box(
            Modifier.fillMaxWidth().height(164.dp).background(
                Brush.linearGradient(listOf(accent, accent.copy(alpha = .55f), Color(0xFF101013)))
            ),
            contentAlignment = Alignment.Center,
        ) {
            AppArtwork(app, 80.dp, 20.dp)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 12.dp, bottom = 14.dp)) {
            Text(
                if (isMj) "FROM MJ" else app.category.uppercase(),
                color = Mj.Red, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                app.name, color = c.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 26.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                app.description.ifBlank { app.category }, color = c.secondary, fontSize = 14.sp,
                lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GetPill(vm, app)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (isMj) "By MJ" else app.author, color = c.secondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SmallCard(vm: MainViewModel, app: AppItem, accent: Color, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    Column(
        Modifier.width(140.dp)
            .shadow(8.dp, RoundedCornerShape(Mj.CardRadius), ambientColor = Color.Black.copy(alpha = .10f))
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale { onOpen(app) }.padding(14.dp),
    ) {
        Box {
            AppArtwork(app, Mj.ArtSize, Mj.ArtRadius)
            Box(
                Modifier.align(Alignment.BottomEnd).size(10.dp).clip(CircleShape)
                    .background(accent).border(1.5.dp, c.card, CircleShape),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(app.name, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(app.category, color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        GetPill(vm, app, compact = true)
    }
}

// ---------------------------------------------------------------- Apps / Games / TV

@Composable
fun AppsScreen(vm: MainViewModel, gamesOnly: Boolean, onOpen: (AppItem) -> Unit) {
    CatalogState(vm) { all ->
        BrowseScreen(
            vm = vm,
            title = if (gamesOnly) "Games" else "Apps",
            pool = if (gamesOnly) MjSections.appsIn(MjSections.Games, all) else all,
            sections = if (gamesOnly) emptyList() else MjSections.browse,
            onOpen = onOpen,
        )
    }
}

@Composable
fun TvScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    CatalogStateAll(vm) { all ->
        BrowseScreen(
            vm = vm,
            title = "TV",
            pool = MjSections.appsIn(MjSections.Tv, all),
            sections = listOf(MjSections.Movies, MjSections.Music, MjSections.Anime, MjSections.Customization),
            onOpen = onOpen,
        )
    }
}

@Composable
private fun BrowseScreen(
    vm: MainViewModel,
    title: String,
    pool: List<AppItem>,
    sections: List<MjSection>,
    onOpen: (AppItem) -> Unit,
) {
    val c = LocalMj.current
    var section by remember(title) { mutableStateOf<MjSection?>(null) }
    var filter by remember(title) { mutableStateOf(MjFilter()) }
    val available = remember(pool, sections) {
        sections.map { it to MjSections.appsIn(it, pool) }.filter { it.second.isNotEmpty() }
    }
    val shown = remember(pool, section, filter, vm.s.installedVersions) {
        val base = if (section == null) pool else MjSections.appsIn(section!!, pool)
        base.mjFiltered(filter, vm.s.installedVersions.keys)
    }
    val listState = rememberLazyListState()
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 140f).coerceIn(0f, 1f)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(), state = listState,
        contentPadding = PaddingValues(bottom = MjBottomPadding),
    ) {
        item(key = "title") { LargeTitle(title, kicker = "${pool.size} apps", collapse = collapse) }
        if (available.isNotEmpty()) {
            item(key = "chips") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState())
                        .padding(horizontal = Mj.Margin, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CategoryChip("All", section == null) { section = null }
                    available.forEach { (sec, secApps) ->
                        CategoryChip("${sec.title} · ${secApps.size}", section == sec) { section = sec }
                    }
                }
            }
            if (section == null) {
                item(key = "divisions-h") { SectionHeader("Divisions", "Every category, organized") }
                items(available, key = { "div-${it.first.id}" }) { (sec, secApps) ->
                    Box(Modifier.animateItem()) {
                        DivisionRow(sec, secApps.size) { section = sec }
                    }
                }
            }
        }
        item(key = "filters") { MjFilterBar(filter) { filter = it } }
        item(key = "charts-h") {
            SectionHeader(
                if (section == null) "Top Charts" else section!!.title,
                "${shown.size} apps",
            )
        }
        itemsIndexed(shown.take(100), key = { _, a -> a.id }) { i, app ->
            Box(Modifier.animateItem()) {
                Column {
                    ChartRow(vm, i + 1, app, onOpen)
                    if (i < minOf(shown.size, 100) - 1) HairlineDivider()
                }
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text("Nothing here yet.", color = c.secondary, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = Mj.Margin, vertical = 20.dp))
            }
        }
    }
}

@Composable
private fun DivisionRow(section: MjSection, count: Int, onClick: () -> Unit) {
    val c = LocalMj.current
    val icon = when (section.id) {
        "movies" -> MjIcons.Film
        "music" -> MjIcons.Music
        "developer" -> MjIcons.Code
        "customization" -> MjIcons.Wand
        "tv" -> MjIcons.Tv
        "games" -> MjIcons.Games
        else -> MjIcons.Apps
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Mj.Margin, vertical = 5.dp)
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale(onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(section.accent),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(section.title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(section.subtitle, color = c.secondary, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("$count", color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(6.dp))
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMj.current
    val bg by animateColorAsState(if (selected) c.pillBg else c.chipBg, label = "chip")
    Box(
        Modifier.clip(CircleShape).background(bg)
            .pressScale(onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, color = if (selected) (if (c.dark) Color.Black else Color.White) else c.ink,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---------------------------------------------------------------- Search

@Composable
fun SearchScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    CatalogState(vm) { apps ->
        val c = LocalMj.current
        var query by remember { mutableStateOf("") }
        var filter by remember { mutableStateOf(MjFilter()) }
        val ctx = LocalContext.current
        var history by remember { mutableStateOf(MjDiscovery.history(ctx)) }
        val results = remember(apps, query, filter, vm.s.installedVersions) {
            val pool = (MjFeatured.all + apps).distinctBy { it.id }
            if (query.isBlank()) emptyList()
            else MjDiscovery.search(pool, query).mjFiltered(filter, vm.s.installedVersions.keys).take(60)
        }
        val trending = remember(apps) {
            apps.sortedByDescending { it.stars ?: 0 }.take(8)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MjBottomPadding)) {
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
            item { MjFilterBar(filter) { filter = it } }
            if (query.isBlank()) {
                if (history.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent Searches", color = c.ink, fontSize = Mj.SectionSize, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("Clear", color = Mj.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { MjDiscovery.clearHistory(ctx); history = emptyList() }.padding(6.dp))
                        }
                    }
                    items(history, key = { "h-$it" }) { h ->
                        Row(Modifier.fillMaxWidth().pressScale { query = h }
                            .padding(horizontal = Mj.Margin, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(MjIcons.Search, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(h, color = c.ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        HairlineDivider(56.dp)
                    }
                }
                item { SectionHeader("Trending Searches") }
                items(trending, key = { "s-${it.id}" }) { app ->
                    Row(
                        Modifier.fillMaxWidth().pressScale { query = app.name }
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
                    ChartRow(vm, null, app) { MjDiscovery.addHistory(ctx, query); MjDiscovery.addRecent(ctx, it.id); onOpen(it) }
                    if (i < results.lastIndex) HairlineDivider(92.dp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Library

@Composable
fun LibraryScreen(vm: MainViewModel, onOpen: (AppItem) -> Unit) {
    var showSettings by remember { mutableStateOf(false) }
    if (showSettings) { MjSettingsScreen(vm) { showSettings = false }; return }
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MjBottomPadding)) {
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
                Text("Updates", color = c.ink, fontSize = Mj.SectionSize, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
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
            item { SectionHeader("Wishlist", "Saved for later") }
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
                    .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
                    .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius)),
            ) {
                SettingsRow("Settings", "Appearance, downloads, sources, storage") { showSettings = true }
                HairlineDivider(20.dp)
                SettingsRow("Appearance", themeLabel(vm.s.theme)) {
                    val next = when (vm.s.theme) { "light" -> "dark"; "dark" -> "system"; else -> "light" }
                    vm.set { it.copy(theme = next) }
                }
                HairlineDivider(20.dp)
                SettingsRow(
                    "Check for MJ Store update",
                    when {
                        vm.otaStatus == "checking" -> "Checking GitHub Releases…"
                        vm.otaRelease != null -> "Version ${vm.otaRelease!!.version} available — tap to update"
                        vm.otaStatus == "uptodate" -> "Version ${com.orion.store.BuildConfig.VERSION_NAME} · up to date"
                        vm.otaError.isNotEmpty() -> vm.otaError
                        else -> "Version ${com.orion.store.BuildConfig.VERSION_NAME}"
                    },
                ) {
                    if (vm.otaRelease != null && vm.otaStatus !in setOf("downloading", "verifying", "installing")) vm.startMjOta()
                    else vm.checkMjUpdate(manual = true)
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
        Modifier.fillMaxWidth().pressScale(onClick).padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = 13.sp)
        }
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
    }
}
