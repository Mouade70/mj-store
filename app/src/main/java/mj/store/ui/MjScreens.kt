package mj.store.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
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
        val altPool = remember(apps) { MjFeatured.all + apps }
        val date = remember { SimpleDateFormat("EEEE · d MMM", Locale.getDefault()).format(Date()) }
        val layout = LocalMjLayout.current
        val listState = rememberLazyListState()
        val collapse = rememberCollapse(listState)
        LazyColumn(
            Modifier.fillMaxSize(), state = listState,
            contentPadding = PaddingValues(bottom = layout.bottomPadding),
        ) {
            item(key = "title") { LargeTitle("Today", kicker = date, collapse = collapse) }
            item(key = "hero") {
                HeroPager(vm, listOf(MjFeatured.music) + featured, onOpen)
            }
            item(key = "from-mj-h") { SectionHeader("From MJ", "Made by Mouade") }
            mjGridItems(MjFeatured.all, layout.columns, key = { "mj-${it.id}" }) { app ->
                ChartRow(vm, null, app, onOpen,
                    horizontalPadding = if (layout.compact) Mj.Margin else Mj.Space4)
            }
            item(key = "alternatives") { MjAlternativesSection(vm, altPool, onOpen) }
            item(key = "trending-h") { SectionHeader("Trending Now", "Most downloaded in the catalog") }
            if (layout.compact) {
                itemsIndexed(trending, key = { _, a -> "t-${a.id}" }) { i, app ->
                    Column {
                        ChartRow(vm, i + 1, app, onOpen)
                        if (i < trending.lastIndex) HairlineDivider()
                    }
                }
            } else {
                mjGridItems(trending.withIndex().toList(), layout.columns,
                    key = { "t-${it.value.id}" }) { (i, app) ->
                    ChartRow(vm, i + 1, app, onOpen, horizontalPadding = Mj.Space4)
                }
            }
            // Every organized division, real catalog apps only, empty ones hidden.
            sections.forEach { (section, sectionApps) ->
                item(key = "sec-${section.id}") {
                    SectionHeader(section.title, "${section.subtitle} · ${sectionApps.size}+ apps")
                }
                if (layout.compact) {
                    item(key = "secrow-${section.id}") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Mj.Margin),
                            horizontalArrangement = Arrangement.spacedBy(Mj.Space12),
                        ) {
                            items(sectionApps, key = { "${section.id}-${it.id}" }) { app ->
                                SmallCard(vm, app, section.accent, onOpen)
                            }
                        }
                    }
                } else {
                    mjGridItems(sectionApps, layout.columns + 1,
                        key = { "${section.id}-${it.id}" }) { app ->
                        SmallCard(vm, app, section.accent, onOpen, fillWidth = true)
                    }
                }
            }
            item(key = "fresh-h") { SectionHeader("Fresh Finds", "Recently added to the catalog") }
            if (layout.compact) {
                item(key = "fresh") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Mj.Margin),
                        horizontalArrangement = Arrangement.spacedBy(Mj.Space12),
                    ) {
                        items(fresh, key = { "f-${it.id}" }) { app -> SmallCard(vm, app, MjSections.accentFor(app), onOpen) }
                    }
                }
            } else {
                mjGridItems(fresh, layout.columns + 1, key = { "f-${it.id}" }) { app ->
                    SmallCard(vm, app, MjSections.accentFor(app), onOpen, fillWidth = true)
                }
            }
            item(key = "count") {
                Text(
                    "${apps.size} Android apps · ${all.count { it.platform.equals(Platform.TV, true) }} TV apps",
                    color = c.secondary, fontSize = Mj.TextCaption,
                    modifier = Modifier.padding(horizontal = Mj.Margin).padding(top = Mj.Space32),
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
            pageSpacing = Mj.Space12,
            modifier = Modifier.fillMaxWidth(),
            beyondViewportPageCount = 1,
        ) { page ->
            // Offset read inside graphicsLayer: paging no longer recomposes
            // every hero card on every scroll frame (v5.3 perf).
            Box(
                Modifier.graphicsLayer {
                    val offset = ((pager.currentPage - page) +
                        pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    val scale = 1f - 0.04f * offset
                    scaleX = scale; scaleY = scale
                    alpha = 1f - 0.3f * offset
                },
            ) { HeroCard(vm, hero[page], page, onOpen) }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = Mj.Space12)
                .semantics { contentDescription = "Featured ${pager.currentPage + 1} of ${hero.size}" },
            horizontalArrangement = Arrangement.Center,
        ) {
            hero.indices.forEach { i ->
                val selected = pager.currentPage == i
                Box(
                    Modifier.padding(horizontal = 3.dp)
                        .size(width = if (selected) Mj.Space20 else 7.dp, height = 7.dp)
                        .clip(CircleShape)
                        .background(if (selected) Mj.Red else LocalMj.current.tertiary),
                )
            }
        }
    }
}

@Composable
private fun HeroCard(vm: MainViewModel, app: AppItem, index: Int, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    val layout = LocalMjLayout.current
    val accent = MjSections.accentFor(app)
    val isMj = app.id == MjFeatured.music.id
    // v5.3 editorial hero: full-bleed accent band, oversized index numeral,
    // artwork + category chip on the band, title/description/GET below.
    // No shadow (border + band carry it) — shadows on pager pages were a
    // per-frame blur cost while swiping.
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale(label = "${app.name}, ${app.category}") { onOpen(app) },
    ) {
        Box(
            Modifier.fillMaxWidth().height(layout.heroHeight).background(
                Brush.linearGradient(listOf(accent, Color(0xFF171310)))
            ),
        ) {
            Text(
                "${index + 1}".padStart(2, '0'),
                color = Color.White.copy(alpha = 0.22f), fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = Mj.Space12),
            )
            Row(
                Modifier.fillMaxSize().padding(Mj.Space16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppArtwork(app, if (layout.compact) 64.dp else Mj.ArtLarge, Mj.RadiusM, decorative = true)
                Spacer(Modifier.width(Mj.Space16))
                Column {
                    Text(
                        if (isMj) "FROM MJ" else app.category.uppercase(),
                        color = Color.White, fontSize = Mj.TextFootnote,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
                        modifier = Modifier.clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = Mj.Space12, vertical = Mj.Space4),
                    )
                    Spacer(Modifier.height(Mj.Space8))
                    Text(
                        if (isMj) "By MJ" else app.author,
                        color = Color.White.copy(alpha = 0.85f), fontSize = Mj.TextCaption,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Mj.Margin)
            .padding(top = Mj.Space12, bottom = Mj.Space12)) {
            Text(
                app.name, color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 28.sp,
                letterSpacing = (-0.4).sp,
            )
            Spacer(Modifier.height(Mj.Space4))
            Text(
                app.description.ifBlank { app.category }, color = c.secondary,
                fontSize = Mj.TextBody, lineHeight = 21.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                GetPill(vm, app)
                Spacer(Modifier.width(Mj.Space12))
                RatingLine(app)
            }
        }
    }
}

@Composable
private fun SmallCard(
    vm: MainViewModel, app: AppItem, accent: Color, onOpen: (AppItem) -> Unit,
    fillWidth: Boolean = false,
) {
    val c = LocalMj.current
    Column(
        (if (fillWidth) Modifier.fillMaxWidth().padding(vertical = Mj.Space8)
         else Modifier.width(140.dp))
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale(label = "${app.name}, ${app.category}") { onOpen(app) }
            .padding(Mj.Space12),
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.height(Mj.Space12))
        AppArtwork(app, Mj.ArtSize, Mj.ArtRadius, decorative = true)
        Spacer(Modifier.height(Mj.Space8))
        Text(app.name, color = c.ink, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(app.category, color = c.secondary, fontSize = Mj.TextFootnote,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val layout = LocalMjLayout.current
    val listState = rememberLazyListState()
    val collapse = rememberCollapse(listState)
    LazyColumn(
        Modifier.fillMaxSize(), state = listState,
        contentPadding = PaddingValues(bottom = layout.bottomPadding),
    ) {
        item(key = "title") { LargeTitle(title, kicker = "${pool.size} apps", collapse = collapse) }
        if (available.isNotEmpty()) {
            item(key = "chips") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState())
                        .padding(horizontal = Mj.Margin, vertical = Mj.Space8),
                    horizontalArrangement = Arrangement.spacedBy(Mj.Space8),
                ) {
                    CategoryChip("All", section == null) { section = null }
                    available.forEach { (sec, secApps) ->
                        CategoryChip("${sec.title} · ${secApps.size}", section == sec) { section = sec }
                    }
                }
            }
            if (section == null) {
                item(key = "divisions-h") { SectionHeader("Divisions", "Every category, organized") }
                mjGridItems(available, layout.columns, key = { "div-${it.first.id}" }) { (sec, secApps) ->
                    DivisionRow(sec, secApps.size, inGrid = !layout.compact) { section = sec }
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
        if (layout.compact) {
            itemsIndexed(shown.take(100), key = { _, a -> a.id }) { i, app ->
                Column {
                    ChartRow(vm, i + 1, app, onOpen)
                    if (i < minOf(shown.size, 100) - 1) HairlineDivider()
                }
            }
        } else {
            mjGridItems(shown.take(100).withIndex().toList(), layout.columns,
                key = { it.value.id }) { (i, app) ->
                ChartRow(vm, i + 1, app, onOpen, horizontalPadding = Mj.Space4)
            }
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text("Nothing here yet.", color = c.secondary, fontSize = Mj.TextBody,
                    modifier = Modifier.padding(horizontal = Mj.Margin, vertical = Mj.Space20))
            }
        }
    }
}

@Composable
private fun DivisionRow(section: MjSection, count: Int, inGrid: Boolean = false, onClick: () -> Unit) {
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
        Modifier.fillMaxWidth()
            .padding(horizontal = if (inGrid) Mj.Space4 else Mj.Margin, vertical = Mj.Space4)
            .clip(RoundedCornerShape(Mj.CardRadius)).background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(Mj.CardRadius))
            .pressScale(label = "${section.title}, $count apps", onClick = onClick)
            .padding(horizontal = Mj.Space16, vertical = Mj.Space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(Mj.ArtXs).clip(RoundedCornerShape(Mj.RadiusS)).background(section.accent),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(Mj.IconSize)) }
        Spacer(Modifier.width(Mj.Space12))
        Column(Modifier.weight(1f)) {
            Text(section.title, color = c.ink, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(section.subtitle, color = c.secondary, fontSize = Mj.TextCaption,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("$count", color = c.secondary, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(Mj.Space4))
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(Mj.IconSizeSmall))
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalMj.current
    val bg = if (selected) c.pillBg else c.chipBg
    Box(
        Modifier.height(Mj.TouchTarget)
            .pressScale(label = label, role = Role.RadioButton, selected = selected, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.clip(CircleShape).background(bg)
                .padding(horizontal = Mj.Space16, vertical = Mj.Space8),
        ) {
            Text(label, color = if (selected) Color.White else c.ink,
                fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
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
        // Free alternative for a daily-app query ("youtube", "spotify", …),
        // resolved against the catalog; its apps are kept out of the plain
        // results below so nothing is listed twice.
        val alternative = remember(apps, query) {
            if (query.isBlank()) null
            else MjAlternatives.forQuery(query, (MjFeatured.all + apps).distinctBy { it.id })
        }
        val results = remember(apps, query, filter, vm.s.installedVersions, alternative) {
            val pool = (MjFeatured.all + apps).distinctBy { it.id }
            if (query.isBlank()) emptyList()
            else MjDiscovery.search(pool, query)
                .filterNot { app -> alternative?.apps?.any { it.second.id == app.id } == true }
                .mjFiltered(filter, vm.s.installedVersions.keys).take(60)
        }
        val trending = remember(apps) {
            apps.sortedByDescending { it.stars ?: 0 }.take(8)
        }
        val layout = LocalMjLayout.current
        LazyColumn(Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = layout.bottomPadding)) {
            item(key = "title") { LargeTitle("Search") }
            item {
                Row(
                    Modifier.padding(horizontal = Mj.Margin, vertical = Mj.Space8)
                        .clip(RoundedCornerShape(Mj.RadiusM)).background(c.glass)
                        .border(0.5.dp, c.glassBorder, RoundedCornerShape(Mj.RadiusM))
                        .padding(start = Mj.Space16, end = Mj.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MjIcons.Search, null, tint = c.secondary, modifier = Modifier.size(Mj.IconSize))
                    Spacer(Modifier.width(Mj.Space12))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("Apps, games, categories…", color = c.tertiary, fontSize = Mj.TextBody)
                        }
                        BasicTextField(
                            value = query, onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.ink, fontSize = Mj.TextBody),
                            cursorBrush = SolidColor(Mj.Red),
                            modifier = Modifier.fillMaxWidth().height(Mj.TouchTarget)
                                .semantics { contentDescription = "Search apps, games, categories" },
                        )
                    }
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier.size(Mj.TouchTarget)
                                .pressScale(label = "Clear search") { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(MjIcons.Close, null, tint = c.secondary,
                                modifier = Modifier.size(Mj.IconSize))
                        }
                    }
                }
            }
            item(key = "filters") { MjFilterBar(filter) { filter = it } }
            if (alternative != null) {
                item(key = "alternative-${alternative.alternative.id}") {
                    MjAlternativeCard(
                        vm, alternative,
                        onOpen = {
                            MjDiscovery.addHistory(ctx, query)
                            MjDiscovery.addRecent(ctx, it.id); onOpen(it)
                        },
                        modifier = Modifier.padding(horizontal = Mj.Margin)
                            .padding(top = Mj.Space12),
                    )
                }
            }
            if (query.isBlank()) {
                if (history.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = Mj.Space24, bottom = Mj.Space4), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent Searches", color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Box(
                                Modifier.height(Mj.TouchTarget)
                                    .pressScale(label = "Clear recent searches") {
                                        MjDiscovery.clearHistory(ctx); history = emptyList()
                                    }.padding(horizontal = Mj.Space8),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Clear", color = Mj.Blue, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    mjGridItems(history, layout.columns, key = { "h-$it" }) { h ->
                        Column {
                            Row(Modifier.fillMaxWidth()
                                .pressScale(label = "Search $h") { query = h }
                                .padding(horizontal = if (layout.compact) Mj.Margin else Mj.Space4,
                                    vertical = Mj.Space12),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(MjIcons.Search, null, tint = c.tertiary, modifier = Modifier.size(Mj.IconSizeSmall))
                                Spacer(Modifier.width(Mj.Space12))
                                Text(h, color = c.ink, fontSize = Mj.TextBody, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (layout.compact) HairlineDivider(56.dp)
                        }
                    }
                }
                item { SectionHeader("Free Alternatives", "Tap a daily app, get the free swap") }
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState())
                            .padding(horizontal = Mj.Margin, vertical = Mj.Space8),
                        horizontalArrangement = Arrangement.spacedBy(Mj.Space8),
                    ) {
                        MjAlternatives.popular.forEach { daily ->
                            CategoryChip(daily, false) { query = daily }
                        }
                    }
                }
                item { SectionHeader("Trending Searches") }
                mjGridItems(trending, layout.columns, key = { "s-${it.id}" }) { app ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth()
                                .pressScale(label = "Search ${app.name}") { query = app.name }
                                .padding(horizontal = if (layout.compact) Mj.Margin else Mj.Space4,
                                    vertical = Mj.Space12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(MjIcons.Search, null, tint = Mj.Red, modifier = Modifier.size(Mj.IconSizeSmall))
                            Spacer(Modifier.width(Mj.Space12))
                            Text(app.name, color = c.ink, fontSize = Mj.TextBody, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (layout.compact) HairlineDivider(56.dp)
                    }
                }
            } else if (results.isEmpty()) {
                // With an alternative card above, "no results" would be a lie.
                if (alternative == null) {
                    item {
                        Column(Modifier.padding(horizontal = Mj.Margin, vertical = Mj.Space32)) {
                            Text("No results for \"$query\"", color = c.ink, fontSize = Mj.TextSubhead, fontWeight = FontWeight.Bold)
                            Text("Try another name or category.", color = c.secondary, fontSize = Mj.TextBody)
                        }
                    }
                }
            } else {
                item { SectionHeader("${results.size} Results") }
                if (layout.compact) {
                    itemsIndexed(results, key = { _, a -> a.id }) { i, app ->
                        ChartRow(vm, null, app, onOpen = { MjDiscovery.addHistory(ctx, query); MjDiscovery.addRecent(ctx, it.id); onOpen(it) })
                        if (i < results.lastIndex) HairlineDivider(92.dp)
                    }
                } else {
                    mjGridItems(results, layout.columns, key = { it.id }) { app ->
                        ChartRow(vm, null, app, onOpen = {
                            MjDiscovery.addHistory(ctx, query); MjDiscovery.addRecent(ctx, it.id); onOpen(it)
                        }, horizontalPadding = Mj.Space4)
                    }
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
    val layout = LocalMjLayout.current
    LazyColumn(Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = layout.bottomPadding)) {
        item {
            LargeTitle("Library", trailing = {
                Box(
                    Modifier.size(Mj.ArtXs).clip(CircleShape).background(Mj.Red)
                        .semantics { contentDescription = "MJ Store" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("MJ", color = Color.White, fontSize = Mj.TextBody, fontWeight = FontWeight.Bold)
                }
            })
        }
        if (downloading.isNotEmpty()) {
            item { SectionHeader("Downloading") }
            mjGridItems(downloading, layout.columns, key = { "dl-${it.id}" }) { app ->
                ChartRow(vm, null, app, onOpen,
                    horizontalPadding = if (layout.compact) Mj.Margin else Mj.Space4)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Mj.Margin).padding(top = Mj.Space24, bottom = Mj.Space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Updates", color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (updates.isNotEmpty()) {
                    Box(
                        Modifier.height(Mj.TouchTarget)
                            .pressScale(label = "Update all ${updates.size} apps") { vm.updateAllNow(updates) }
                            .padding(horizontal = Mj.Space8),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Update All", color = Mj.Blue, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (updates.isEmpty()) {
            item {
                Text("All your apps are up to date.", color = c.secondary, fontSize = Mj.TextBody,
                    modifier = Modifier.padding(horizontal = Mj.Margin, vertical = Mj.Space8))
            }
        } else {
            if (layout.compact) {
                itemsIndexed(updates, key = { _, a -> "u-${a.id}" }) { i, app ->
                    ChartRow(vm, null, app, onOpen)
                    if (i < updates.lastIndex) HairlineDivider(92.dp)
                }
            } else {
                mjGridItems(updates, layout.columns, key = { "u-${it.id}" }) { app ->
                    ChartRow(vm, null, app, onOpen, horizontalPadding = Mj.Space4)
                }
            }
        }
        if (favorites.isNotEmpty()) {
            item { SectionHeader("Wishlist", "Saved for later") }
            if (layout.compact) {
                itemsIndexed(favorites, key = { _, a -> "fav-${a.id}" }) { i, app ->
                    ChartRow(vm, null, app, onOpen)
                    if (i < favorites.lastIndex) HairlineDivider(92.dp)
                }
            } else {
                mjGridItems(favorites, layout.columns, key = { "fav-${it.id}" }) { app ->
                    ChartRow(vm, null, app, onOpen, horizontalPadding = Mj.Space4)
                }
            }
        }
        if (installed.isNotEmpty()) {
            item { SectionHeader("Installed", "${installed.size} apps from MJ Store") }
            if (layout.compact) {
                itemsIndexed(installed, key = { _, a -> "in-${a.id}" }) { i, app ->
                    ChartRow(vm, null, app, onOpen)
                    if (i < installed.lastIndex) HairlineDivider(92.dp)
                }
            } else {
                mjGridItems(installed, layout.columns, key = { "in-${it.id}" }) { app ->
                    ChartRow(vm, null, app, onOpen, horizontalPadding = Mj.Space4)
                }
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
                HairlineDivider(Mj.Space20)
                SettingsRow("Appearance", themeLabel(vm.s.theme)) {
                    val next = when (vm.s.theme) { "light" -> "dark"; "dark" -> "system"; else -> "light" }
                    vm.set { it.copy(theme = next) }
                }
                HairlineDivider(Mj.Space20)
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
                HairlineDivider(Mj.Space20)
                SettingsRow("Refresh catalog", null) { vm.loadApps(true) }
                HairlineDivider(Mj.Space20)
                SettingsRow("Source code", "github.com/Mouade70/mj-store") {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Defaults.MJ_REPO_URL)))
                }
            }
            Text(
                "MJ Store is free and open source under GPL-3.0. Catalog data comes from the public Orion-Data feed; the store engine keeps its original attribution in the source code.",
                color = c.secondary, fontSize = Mj.TextFootnote, lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = Mj.Margin).padding(top = Mj.Space12),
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
        Modifier.fillMaxWidth()
            .pressScale(label = if (subtitle != null) "$title, $subtitle" else title, onClick = onClick)
            .padding(horizontal = Mj.Space16, vertical = Mj.Space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = Mj.TextBody)
            if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = Mj.TextCaption)
        }
        Icon(MjIcons.ChevronNext, null, tint = c.tertiary, modifier = Modifier.size(Mj.IconSizeSmall))
    }
}
