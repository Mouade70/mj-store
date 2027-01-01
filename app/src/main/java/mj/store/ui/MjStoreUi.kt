package mj.store.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.orion.store.data.AppItem
import com.orion.store.data.Defaults
import com.orion.store.data.Platform
import com.orion.store.data.normalizePackageName
import com.orion.store.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MJ Store UI v2.0.0 — rebuilt from zero (first line of code), 2027-01-01.
 * Old Orion screens were deleted, not reskinned. Only the engine is kept:
 * catalog fetch, download/install/update state in [MainViewModel].
 * Layout pattern: iOS 26 App Store (Today editorial, charts, GET pills,
 * floating Liquid Glass tab bar) with MJ identity. Original code/assets.
 */

enum class MjTab(val label: String, val icon: ImageVector) {
    TODAY("Today", MjIcons.Today),
    APPS("Apps", MjIcons.Apps),
    GAMES("Games", MjIcons.Games),
    TV("TV", MjIcons.Tv),
    SEARCH("Search", MjIcons.Search),
    LIBRARY("Library", MjIcons.Library),
}

/**
 * Static fallback only. Live screens read LocalMjLayout.current.bottomPadding
 * (bar + safe area + OTA banner) so content never hides under floating chrome.
 */
val MjBottomPadding = Mj.BottomPadding

/**
 * Card/row press feedback: quick spring scale down, settle back on release.
 * Every pressable also carries accessibility semantics: [label] is the
 * TalkBack name (defaults to visible text merging), [role] the control
 * type, [selected] for tabs/chips/toggles. Callers guarantee the
 * [Mj.TouchTarget] (48dp) hit area — visual pills stay small inside it.
 */
@Composable
fun Modifier.pressScale(
    label: String? = null,
    role: Role = Role.Button,
    selected: Boolean? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(stiffness = 520f, dampingRatio = 0.78f), label = "press",
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
        .semantics(mergeDescendants = label != null) {
            this.role = role
            if (label != null) contentDescription = label
            if (selected != null) this.selected = selected
        }
        .clickable(interactionSource = interaction, indication = null,
            onClickLabel = label, role = role) { onClick() }
}

/** Grid rows inside a LazyColumn: 1 column compact, 2 medium, 3 expanded. */
fun <T> LazyListScope.mjGridItems(
    items: List<T>,
    columns: Int,
    key: (T) -> Any,
    cell: @Composable (T) -> Unit,
) {
    if (columns <= 1) {
        items(items, key = { key(it) }) { Box(Modifier.animateItem()) { cell(it) } }
        return
    }
    items(items.chunked(columns), key = { key(it.first()) }) { row ->
        Row(
            Modifier.animateItem().fillMaxWidth()
                .padding(horizontal = Mj.Margin),
            horizontalArrangement = Arrangement.spacedBy(Mj.Space16),
        ) {
            row.forEach { item -> Box(Modifier.weight(1f)) { cell(item) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun MjRoot(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateSafe()
    MjTheme(settings.theme, settings.materialYouEnabled) {
        val c = LocalMj.current
        var tab by remember { mutableStateOf(MjTab.TODAY) }
        val ctx = LocalContext.current
        var onboarding by remember {
            mutableStateOf(!ctx.getSharedPreferences("mj", 0).getBoolean("onboarded_v3", false))
        }
        var detail by remember { mutableStateOf<AppItem?>(null) }
        LaunchedEffect(settings.mjSources) { MjExtraApps.refresh(vm) }
        // Deep links / downloads select an app in the engine: open it here.
        LaunchedEffect(vm.selectedApp?.id) {
            vm.selectedApp?.let { if (detail?.id != it.id) detail = it }
        }
        BackHandler(enabled = detail != null) { detail = null; vm.selectedApp = null }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val density = LocalDensity.current
        val bottomInset = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        val otaVisible = vm.otaRelease != null && !(vm.otaDismissed && vm.otaStatus == "available")
        // Adaptive shell: window width picks compact bottom bar vs
        // medium/expanded navigation rail + centered max-width content.
        BoxWithConstraints(Modifier.fillMaxSize().background(c.canvas)) {
            val layout = MjLayout.forWidth(maxWidth, bottomInset, otaVisible)
            androidx.compose.runtime.CompositionLocalProvider(LocalMjLayout provides layout) {
                Box(Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = detail,
                        transitionSpec = {
                            val dir = if (rtl) -1 else 1
                            if (targetState != null)
                                (slideInHorizontally(spring(stiffness = 300f, dampingRatio = 0.92f)) { dir * it / 4 } +
                                    scaleIn(spring(stiffness = 300f, dampingRatio = 0.92f), initialScale = 0.96f) +
                                    fadeIn(tween(180))) togetherWith
                                    (scaleOut(tween(220), targetScale = 0.97f) + fadeOut(tween(180)))
                            else
                                (scaleIn(tween(240), initialScale = 0.97f) + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(spring(stiffness = 300f, dampingRatio = 0.92f)) { dir * it / 4 } +
                                        scaleOut(tween(220), targetScale = 0.96f) + fadeOut(tween(160)))
                        },
                        label = "detail",
                    ) { app ->
                        if (app != null) {
                            MjCenteredContent(layout) {
                                MjDetail(vm, app, onBack = { detail = null; vm.selectedApp = null }, onOpen = { detail = it })
                            }
                        } else if (layout.compact) {
                            Box(Modifier.fillMaxSize()) {
                                MjTabContent(vm, tab, rtl) { detail = it }
                                // Scrim: content fades into the canvas before
                                // the floating bar, never readable behind it.
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                                    Box(
                                        Modifier.fillMaxWidth().height(layout.bottomPadding + Mj.Space40)
                                            .background(Brush.verticalGradient(
                                                listOf(Color.Transparent, c.canvas.copy(alpha = .94f))))
                                    )
                                }
                                Column(
                                    Modifier.fillMaxSize().navigationBarsPadding(),
                                    verticalArrangement = Arrangement.Bottom,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    MjOtaBanner(vm)
                                    GlassTabBar(tab, vm.libraryUpdates.size + if (vm.otaRelease != null) 1 else 0) { tab = it }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxSize()) {
                                MjNavigationRail(tab, vm.libraryUpdates.size + if (vm.otaRelease != null) 1 else 0) { tab = it }
                                Box(Modifier.weight(1f).fillMaxSize()) {
                                    MjCenteredContent(layout) {
                                        MjTabContent(vm, tab, rtl) { detail = it }
                                    }
                                    Column(
                                        Modifier.fillMaxSize().navigationBarsPadding(),
                                        verticalArrangement = Arrangement.Bottom,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) { MjOtaBanner(vm) }
                                }
                            }
                        }
                    }
                    SnackbarHost(
                        vm.snackbar,
                        Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = layout.bottomPadding + Mj.Space8),
                    )
                    if (onboarding) MjOnboarding {
                        ctx.getSharedPreferences("mj", 0).edit().putBoolean("onboarded_v3", true).apply()
                        onboarding = false
                    }
                }
            }
        }
    }
}

/** Centered max-width column on medium/expanded; full width on compact. */
@Composable
private fun MjCenteredContent(layout: MjLayout, content: @Composable () -> Unit) {
    if (layout.compact) {
        Box(Modifier.fillMaxSize()) { content() }
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = layout.contentMaxWidth).fillMaxSize()) { content() }
        }
    }
}

@Composable
private fun MjTabContent(vm: MainViewModel, tab: MjTab, rtl: Boolean, onOpen: (AppItem) -> Unit) {
    AnimatedContent(
        targetState = tab, label = "tab",
        transitionSpec = {
            val dir = (if (targetState.ordinal >= initialState.ordinal) 1 else -1) * if (rtl) -1 else 1
            (slideInHorizontally(spring(stiffness = 380f, dampingRatio = 0.95f)) { dir * it / 10 } +
                scaleIn(tween(240), initialScale = 0.985f) + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(200)) { -dir * it / 14 } + fadeOut(tween(160)))
        },
    ) { t ->
        when (t) {
            MjTab.TODAY -> TodayScreen(vm, onOpen)
            MjTab.APPS -> AppsScreen(vm, gamesOnly = false, onOpen = onOpen)
            MjTab.GAMES -> AppsScreen(vm, gamesOnly = true, onOpen = onOpen)
            MjTab.TV -> TvScreen(vm, onOpen)
            MjTab.SEARCH -> SearchScreen(vm, onOpen)
            MjTab.LIBRARY -> LibraryScreen(vm, onOpen)
        }
    }
}

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateSafe(): androidx.compose.runtime.State<T> =
    collectAsState()


// ---------------------------------------------------------------- OTA banner

/** Real MJ Store OTA banner: shows when GitHub Releases has a newer MJ Store. */
@Composable
fun MjOtaBanner(vm: MainViewModel) {
    val rel = vm.otaRelease ?: return
    if (vm.otaDismissed && vm.otaStatus == "available") return
    val c = LocalMj.current
    val busy = vm.otaStatus in setOf("downloading", "verifying", "installing", "checking")
    val label = when (vm.otaStatus) {
        "downloading" -> "Downloading ${vm.otaProgress}%"
        "verifying" -> "Verifying…"
        "installing" -> "Installing…"
        "ready" -> "Install"
        "error" -> "Retry"
        else -> "Update"
    }
    Column(
        Modifier.padding(horizontal = Mj.Margin).padding(bottom = Mj.Space8)
            .widthIn(max = Mj.ContentMaxMedium).fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(Mj.RadiusXl), ambientColor = Color.Black.copy(alpha = .16f))
            .clip(RoundedCornerShape(Mj.RadiusXl)).background(c.glass)
            .border(0.5.dp, c.glassBorder, RoundedCornerShape(Mj.RadiusXl))
            .padding(start = Mj.Space20, end = Mj.Space12, top = Mj.Space8, bottom = Mj.Space8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("MJ Store ${rel.version} is available", color = c.ink,
                    fontSize = Mj.TextBody, fontWeight = FontWeight.Bold)
                Text(
                    if (vm.otaError.isNotEmpty()) vm.otaError
                    else "You have ${com.orion.store.BuildConfig.VERSION_NAME}" +
                        if (rel.sizeBytes > 0) " · ${rel.sizeBytes / 1024 / 1024} MB" else "",
                    color = if (vm.otaError.isNotEmpty()) Mj.Red else c.secondary,
                    fontSize = Mj.TextCaption,
                )
            }
            if (vm.otaStatus == "available") {
                Box(
                    Modifier.height(Mj.TouchTarget)
                        .pressScale(label = "Dismiss update banner") { vm.dismissMjOta() }
                        .padding(horizontal = Mj.Space12),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Later", color = c.secondary, fontSize = Mj.TextBody,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            Box(
                Modifier.height(Mj.TouchTarget)
                    .then(if (busy) Modifier.semantics { contentDescription = label }
                          else Modifier.pressScale(label = "$label MJ Store ${rel.version}") { vm.startMjOta() }),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(Mj.RadiusPill))
                        .background(if (busy) c.cardAlt else Mj.Blue)
                        .padding(horizontal = Mj.Space20, vertical = Mj.Space8),
                ) {
                    Text(label, color = if (busy) c.secondary else Color.White,
                        fontSize = Mj.TextBody, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (vm.otaStatus == "downloading") {
            Spacer(Modifier.height(Mj.Space8))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(Mj.RadiusPill)).background(c.cardAlt)) {
                Box(Modifier.fillMaxWidth(vm.otaProgress / 100f).height(5.dp)
                    .clip(RoundedCornerShape(Mj.RadiusPill)).background(Mj.Blue))
            }
        }
    }
}

// ---------------------------------------------------------------- navigation

@Composable
private fun GlassTabBar(tab: MjTab, updateCount: Int, onTab: (MjTab) -> Unit) {
    val c = LocalMj.current
    Box(
        Modifier.padding(horizontal = Mj.NavMargin).padding(bottom = Mj.NavBottomGap)
            .widthIn(max = Mj.ContentMaxMedium).fillMaxWidth().height(Mj.NavHeight)
            .shadow(18.dp, RoundedCornerShape(Mj.NavRadius), ambientColor = Color.Black.copy(alpha = .18f))
            .mjGlass(Mj.NavRadius, c.glass, c.glassBorder)
            .padding(6.dp),
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MjTab.entries.forEach { t ->
                MjNavItem(t, selected = t == tab, updateCount = updateCount,
                    modifier = Modifier.weight(1f).fillMaxSize()) { onTab(t) }
            }
        }
    }
}

/** Medium/expanded navigation rail: same glass identity, vertical. */
@Composable
private fun MjNavigationRail(tab: MjTab, updateCount: Int, onTab: (MjTab) -> Unit) {
    val c = LocalMj.current
    Column(
        Modifier.width(Mj.RailWidth).fillMaxSize()
            .background(c.glass)
            .border(0.5.dp, c.glassBorder)
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = Mj.Space8, vertical = Mj.Space16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Mj.Space4),
    ) {
        Box(
            Modifier.size(Mj.ArtSmall).clip(RoundedCornerShape(Mj.RadiusM)).background(Mj.Red)
                .clearAndSetSemantics { contentDescription = "MJ Store" },
            contentAlignment = Alignment.Center,
        ) {
            Text("MJ", color = Color.White, fontSize = Mj.TextBody, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(Mj.Space16))
        MjTab.entries.forEach { t ->
            MjNavItem(t, selected = t == tab, updateCount = updateCount,
                modifier = Modifier.fillMaxWidth().height(56.dp)) { onTab(t) }
        }
    }
}

@Composable
private fun MjNavItem(
    t: MjTab, selected: Boolean, updateCount: Int,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val c = LocalMj.current
    val bg by animateColorAsState(if (selected) c.pillBg else Color.Transparent, label = "pill")
    val fg = if (selected) (if (c.dark) Color.Black else Color.White) else c.secondary
    val tabScale by animateFloatAsState(if (selected) 1.08f else 1f,
        spring(stiffness = 420f, dampingRatio = 0.72f), label = "tabScale")
    val badge = if (t == MjTab.LIBRARY && updateCount > 0) updateCount else 0
    Box(
        modifier.clip(RoundedCornerShape(26.dp)).background(bg)
            .pressScale(
                label = if (badge > 0) "${t.label}, $badge updates" else t.label,
                role = Role.Tab, selected = selected, onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(t.icon, null, tint = fg,
                    modifier = Modifier.size(Mj.IconSize)
                        .graphicsLayer { scaleX = tabScale; scaleY = tabScale })
                if (badge > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-4).dp)
                            .clip(CircleShape).background(Mj.Red)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text("$badge", color = Color.White, fontSize = Mj.TextFootnote, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(t.label, color = fg, fontSize = Mj.TextFootnote, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- shared

/**
 * Canonical icon decode size for a display size. Bucketing (instead of size*3 per call site)
 * means the same app reuses one memory/disk entry across rows, cards and hero, and matches
 * the catalog warm-up in MainViewModel (192) — no duplicate downloads, no blank re-decode
 * when navigating. Detail (104dp) gets the larger bucket so it never upscales a row icon.
 */
internal fun artworkPx(size: androidx.compose.ui.unit.Dp): Int = when {
    size.value <= 64f -> 192
    size.value <= 80f -> 256
    else -> 384
}

/** Deterministic, purple-free tint per app name: same placeholder colour on every surface. */
private fun artworkTint(name: String): Color {
    val palette = listOf(
        Color(0xFFE5484D), Color(0xFFF76B15), Color(0xFFFFB224), Color(0xFF30A46C),
        Color(0xFF12A594), Color(0xFF0091FF), Color(0xFF3E63DD), Color(0xFFE93D82),
    )
    return palette[(name.hashCode() and Int.MAX_VALUE) % palette.size]
}

/**
 * Never-blank artwork placeholder: tinted initial, plus a shimmer sweep while loading.
 * Rendered under the image, so loading/error/blank-icon all show this instead of an
 * empty tile; removed once the official icon succeeds (stops the animation too).
 */
@Composable
fun MjArtworkPlaceholder(name: String, fontSize: androidx.compose.ui.unit.TextUnit, shimmer: Boolean) {
    val c = LocalMj.current
    val tint = artworkTint(name)
    Box(
        Modifier.fillMaxSize()
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.22f), c.cardAlt))),
        contentAlignment = Alignment.Center,
    ) {
        if (shimmer) {
            val transition = rememberInfiniteTransition(label = "artShimmer")
            val x by transition.animateFloat(
                -1f, 2f,
                infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
                label = "artShimmerX",
            )
            Box(
                Modifier.fillMaxWidth(0.55f).fillMaxHeight()
                    .offset(x = (x * 72f).dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        ),
                    ),
            )
        }
        Text(
            name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
            color = c.secondary, fontWeight = FontWeight.Bold, fontSize = fontSize,
        )
    }
}

@Composable
fun AppArtwork(
    app: AppItem, size: androidx.compose.ui.unit.Dp,
    radius: androidx.compose.ui.unit.Dp = Mj.ArtRadius,
    decorative: Boolean = false,
) {
    val c = LocalMj.current
    // 0 = loading, 1 = success, 2 = error/blank. Keyed by icon+bucket so a recycled row
    // never inherits the previous app's state.
    val px = artworkPx(size)
    var state by remember(app.icon, px) { mutableStateOf(if (app.icon.isBlank()) 2 else 0) }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(c.cardAlt)
            .border(0.5.dp, c.hairline, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        if (state != 1) {
            MjArtworkPlaceholder(app.name, (size.value * 0.42f).sp, shimmer = state == 0)
        }
        if (app.icon.isNotBlank()) {
            val ctx = LocalContext.current
            // Same optimized URL the catalog warm-up prefetches -> cache hits,
            // downsampled WebP instead of full-size originals while scrolling.
            // (wsrv/Play CDN also rasterise SVG sources, so no SVG decoder is needed.)
            val request = remember(app.icon, px) {
                coil3.request.ImageRequest.Builder(ctx)
                    .data(com.orion.store.data.optimizedImageUrl(app.icon, px, px))
                    // Crossfade comes from the ImageLoader (180ms, off in Lite).
                    .size(px)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = if (decorative) null else app.name, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onLoading = { state = 0 },
                onSuccess = { state = 1 },
                onError = { state = 2 },
            )
        }
    }
}

@Composable
fun GetPill(vm: MainViewModel, app: AppItem, compact: Boolean = false) {
    val c = LocalMj.current
    val ctx = LocalContext.current
    val pkg = normalizePackageName(app.packageName)
    val installed = app.id in vm.s.installedVersions || (pkg.isNotEmpty() && pkg in vm.installedPackagesMap)
    val hasUpdate = vm.libraryUpdates.any { it.id == app.id }
    val progress = vm.dlProgress[app.id] ?: vm.d.downloadProgress[app.id]
    val downloading = app.id in vm.d.activeDownloads || progress != null
    val label = when {
        downloading -> "${((progress ?: 0f) * 100).toInt()}%"
        hasUpdate -> "UPDATE"
        installed -> "OPEN"
        else -> "GET"
    }
    val actionLabel = when {
        downloading -> "Cancel download of ${app.name}, $label downloaded"
        hasUpdate -> "Update ${app.name}"
        installed -> "Open ${app.name}"
        else -> "Get ${app.name}"
    }
    val animatedProgress by animateFloatAsState(progress ?: 0f, tween(280), label = "dl")
    // 48dp hit area around the 32dp visual pill.
    Box(
        Modifier.height(Mj.TouchTarget)
            .pressScale(label = actionLabel) {
                when {
                    downloading -> vm.cancelDownload(app.id)
                    installed && !hasUpdate -> {
                        val launch = pkg.takeIf { it.isNotEmpty() }
                            ?.let { ctx.packageManager.getLaunchIntentForPackage(it) }
                        if (launch != null) ctx.startActivity(launch) else vm.download(app)
                    }
                    else -> vm.download(app)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.height(Mj.GetHeight).clip(CircleShape)
                .background(if (hasUpdate || downloading) Mj.Red else c.getBg)
                .animateContentSize(spring(stiffness = 420f, dampingRatio = 0.85f))
                .padding(horizontal = if (compact) Mj.Space16 else 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (downloading) {
                Box(
                    Modifier.matchParentSize().graphicsLayer {
                        scaleX = animatedProgress.coerceIn(0f, 1f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }.background(Color.White.copy(alpha = 0.28f)),
                )
            }
            Text(label, color = if (hasUpdate || downloading) Color.White else c.getInk,
                fontSize = Mj.TextBody, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
        }
    }
}

@Composable
fun RatingLine(app: AppItem, showCount: Boolean = true) {
    val c = LocalMj.current
    val stars = app.stars
    val downloads = app.downloadCount
    if (stars == null && downloads == null) return // category already shown above; never duplicate it
    val spoken = listOfNotNull(
        stars?.let { "${formatCount(it.toLong())} stars" },
        if (showCount) downloads?.let { "${formatCount(it)} downloads" } else null,
    ).joinToString(", ")
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (stars != null) {
            Icon(MjIcons.Star, null, tint = c.tertiary, modifier = Modifier.size(Mj.TextFootnote.value.dp))
            Text(formatCount(stars.toLong()), color = c.secondary, fontSize = Mj.TextCaption)
        }
        if (showCount && downloads != null) {
            if (stars != null) Text("·", color = c.tertiary, fontSize = Mj.TextCaption)
            Icon(MjIcons.Download, null, tint = c.tertiary, modifier = Modifier.size(Mj.TextFootnote.value.dp))
            Text(formatCount(downloads), color = c.secondary, fontSize = Mj.TextCaption)
        }
    }
}

fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
    else -> "$n"
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null) {
    val c = LocalMj.current
    Column(
        Modifier.padding(horizontal = Mj.Margin)
            .padding(top = Mj.Space24, bottom = Mj.Space12)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(title, color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
        if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = Mj.TextBody)
    }
}

@Composable
fun LargeTitle(title: String, kicker: String? = null, collapse: Float = 0f, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = Mj.Margin).padding(top = Mj.Space12, bottom = Mj.Space8),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            if (kicker != null) Text(kicker.uppercase(), color = c.secondary, fontSize = Mj.TextFootnote, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            // 28sp large title collapsing to the 22sp section size on scroll.
            Text(title, color = c.ink,
                fontSize = (Mj.TextTitle.value - 6f * collapse.coerceIn(0f, 1f)).sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 1)
        }
        trailing?.invoke()
    }
}

@Composable
fun ChartRow(
    vm: MainViewModel, rank: Int?, app: AppItem, onOpen: (AppItem) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp = Mj.Margin,
) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth()
            .pressScale(label = "${app.name}, ${app.category}") { onOpen(app) }
            .padding(horizontal = horizontalPadding, vertical = Mj.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) {
            Text("$rank", color = c.ink, fontSize = Mj.TextSubhead, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(30.dp), textAlign = TextAlign.Start)
        }
        AppArtwork(app, Mj.ArtSize, decorative = true)
        Spacer(Modifier.width(Mj.Space12))
        Column(Modifier.weight(1f)) {
            Text(app.name, color = c.ink, fontSize = Mj.TextBody, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.category, color = c.secondary, fontSize = Mj.TextCaption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RatingLine(app)
        }
        Spacer(Modifier.width(Mj.Space8))
        GetPill(vm, app, compact = true)
    }
}

@Composable
fun HairlineDivider(startIndent: androidx.compose.ui.unit.Dp = 110.dp) {
    val c = LocalMj.current
    Box(Modifier.padding(start = startIndent, end = Mj.Margin).fillMaxWidth().height(0.5.dp).background(c.hairline))
}

@Composable
fun CatalogState(vm: MainViewModel, content: @Composable (List<AppItem>) -> Unit) =
    CatalogStatePlatform(vm, Platform.ANDROID, content)

/** Every platform (Android + TV) for the Today divisions and the TV tab. */
@Composable
fun CatalogStateAll(vm: MainViewModel, content: @Composable (List<AppItem>) -> Unit) =
    CatalogStatePlatform(vm, null, content)

@Composable
private fun CatalogStatePlatform(
    vm: MainViewModel, platform: String?, content: @Composable (List<AppItem>) -> Unit,
) {
    val c = LocalMj.current
    val extra = MjExtraApps.apps
    val apps = remember(vm.d.apps, extra, platform) {
        val all = if (extra.isEmpty()) vm.d.apps else vm.d.apps + extra
        if (platform == null) all
        else all.filter { it.platform.equals(platform, ignoreCase = true) }
    }
    when {
        apps.isNotEmpty() -> content(apps)
        vm.loading -> MjLoadingState()
        else -> Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(Mj.Space32),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(MjIcons.Bag, null, tint = c.tertiary, modifier = Modifier.size(Mj.ArtSize))
            Spacer(Modifier.height(Mj.Space16))
            Text("No apps loaded", color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(Mj.Space8))
            Text(vm.catalogError ?: "Check your connection and try again.",
                color = c.secondary, fontSize = Mj.TextBody, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Mj.Space20))
            MjPrimaryButton("Try Again", { vm.loadApps(true) })
        }
    }
}
