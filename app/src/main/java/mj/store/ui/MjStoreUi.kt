package mj.store.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.crossfade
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

/** Content bottom padding so the floating glass bar never overlaps content. */
val MjBottomPadding = Mj.BottomPadding // 140dp, see Mj tokens

/** Card/row press feedback: quick spring scale down, settle back on release. */
@Composable
fun Modifier.pressScale(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.965f else 1f,
        spring(stiffness = 520f, dampingRatio = 0.78f), label = "press",
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null) { onClick() }
}

@Composable
fun MjRoot(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateSafe()
    MjTheme(settings.theme, settings.materialYouEnabled) {
        val c = LocalMj.current
        var tab by remember { mutableStateOf(MjTab.TODAY) }
        val ctx = androidx.compose.ui.platform.LocalContext.current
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
        Box(Modifier.fillMaxSize().background(c.canvas)) {
            AnimatedContent(
                targetState = detail,
                transitionSpec = {
                    if (targetState != null)
                        (slideInHorizontally(spring(stiffness = 300f, dampingRatio = 0.92f)) { it / 4 } +
                            scaleIn(spring(stiffness = 300f, dampingRatio = 0.92f), initialScale = 0.96f) +
                            fadeIn(tween(180))) togetherWith
                            (scaleOut(tween(220), targetScale = 0.97f) + fadeOut(tween(180)))
                    else
                        (scaleIn(tween(240), initialScale = 0.97f) + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(spring(stiffness = 300f, dampingRatio = 0.92f)) { it / 4 } +
                                scaleOut(tween(220), targetScale = 0.96f) + fadeOut(tween(160)))
                },
                label = "detail",
            ) { app ->
                if (app != null) {
                    MjDetail(vm, app, onBack = { detail = null; vm.selectedApp = null }, onOpen = { detail = it })
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            AnimatedContent(targetState = tab, label = "tab",
                                transitionSpec = {
                                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    (slideInHorizontally(spring(stiffness = 380f, dampingRatio = 0.95f)) { dir * it / 10 } +
                                        scaleIn(tween(240), initialScale = 0.985f) + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(tween(200)) { -dir * it / 14 } + fadeOut(tween(160)))
                                }) { t ->
                                when (t) {
                                    MjTab.TODAY -> TodayScreen(vm) { detail = it }
                                    MjTab.APPS -> AppsScreen(vm, gamesOnly = false) { detail = it }
                                    MjTab.GAMES -> AppsScreen(vm, gamesOnly = true) { detail = it }
                                    MjTab.TV -> TvScreen(vm) { detail = it }
                                    MjTab.SEARCH -> SearchScreen(vm) { detail = it }
                                    MjTab.LIBRARY -> LibraryScreen(vm) { detail = it }
                                }
                            }
                        }
                    }
                    // Scrim: content fades into the canvas before it reaches
                    // the floating bar, so text is never readable behind it.
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(150.dp).background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, c.canvas.copy(alpha = .94f)),
                                )
                            )
                        )
                    }
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        MjOtaBanner(vm)
                        GlassTabBar(tab, vm.libraryUpdates.size + if (vm.otaRelease != null) 1 else 0) { tab = it }
                    }
                }
            }
            SnackbarHost(vm.snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp))
            if (onboarding) MjOnboarding {
                ctx.getSharedPreferences("mj", 0).edit().putBoolean("onboarded_v3", true).apply()
                onboarding = false
            }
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
        Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black.copy(alpha = .16f))
            .clip(RoundedCornerShape(24.dp)).background(c.glass)
            .border(0.5.dp, c.glassBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MJ Store ${rel.version} is available", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (vm.otaError.isNotEmpty()) vm.otaError
                    else "You have ${com.orion.store.BuildConfig.VERSION_NAME}" +
                        if (rel.sizeBytes > 0) " · ${rel.sizeBytes / 1024 / 1024} MB" else "",
                    color = if (vm.otaError.isNotEmpty()) Mj.Red else c.secondary, fontSize = 13.sp,
                )
            }
            if (vm.otaStatus == "available") {
                Text("Later", color = c.secondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { vm.dismissMjOta() }.padding(8.dp))
            }
            Box(
                Modifier.clip(RoundedCornerShape(999.dp)).background(if (busy) c.cardAlt else Mj.Blue)
                    .then(if (busy) Modifier else Modifier.clickable { vm.startMjOta() })
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) {
                Text(label, color = if (busy) c.secondary else Color.White,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (vm.otaStatus == "downloading") {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(c.cardAlt)) {
                Box(Modifier.fillMaxWidth(vm.otaProgress / 100f).height(5.dp)
                    .clip(RoundedCornerShape(99.dp)).background(Mj.Blue))
            }
        }
    }
}

// ---------------------------------------------------------------- glass bar

@Composable
private fun GlassTabBar(tab: MjTab, updateCount: Int, onTab: (MjTab) -> Unit) {
    val c = LocalMj.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier.padding(horizontal = Mj.TabMargin).padding(bottom = 14.dp)
            .fillMaxWidth().height(Mj.TabHeight)
            .shadow(18.dp, RoundedCornerShape(Mj.TabRadius), ambientColor = Color.Black.copy(alpha = .18f))
            .mjGlass(Mj.TabRadius, c.glass, c.glassBorder)
            .padding(6.dp),
    ) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MjTab.entries.forEach { t ->
                val selected = t == tab
                val bg by animateColorAsState(if (selected) c.pillBg else Color.Transparent, label = "pill")
                val fg = if (selected) (if (c.dark) Color.Black else Color.White) else c.secondary
                val tabScale by animateFloatAsState(if (selected) 1.08f else 1f,
                    spring(stiffness = 420f, dampingRatio = 0.72f), label = "tabScale")
                Box(
                    Modifier.weight(1f).fillMaxSize()
                        .clip(RoundedCornerShape(26.dp)).background(bg)
                        .pressScale { onTab(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(t.icon, t.label, tint = fg, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = tabScale; scaleY = tabScale })
                            if (t == MjTab.LIBRARY && updateCount > 0) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-4).dp)
                                        .clip(CircleShape).background(Mj.Red)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text("$updateCount", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(t.label, color = fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (rtl) Spacer(Modifier.size(0.dp))
    }
}

// ---------------------------------------------------------------- shared

@Composable
fun AppArtwork(app: AppItem, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp = Mj.ArtRadius) {
    val c = LocalMj.current
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(c.cardAlt)
            .border(0.5.dp, c.hairline, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        if (app.icon.isNotBlank()) {
            val ctx = LocalContext.current
            val px = (size.value * 3).toInt().coerceIn(96, 512)
            // Same optimized URL the catalog warm-up prefetches -> cache hits,
            // downsampled WebP instead of full-size originals while scrolling.
            val request = remember(app.icon, px) {
                coil3.request.ImageRequest.Builder(ctx)
                    .data(com.orion.store.data.optimizedImageUrl(app.icon, px, px))
                    .size(px).crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = app.name, modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(app.name.take(1).uppercase(), color = c.secondary, fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp)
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
    val animatedProgress by animateFloatAsState(progress ?: 0f, tween(280), label = "dl")
    Box(
        Modifier.height(Mj.GetHeight).clip(CircleShape)
            .background(if (hasUpdate || downloading) Mj.Red else c.getBg)
            .animateContentSize(spring(stiffness = 420f, dampingRatio = 0.85f))
            .pressScale {
                when {
                    downloading -> vm.cancelDownload(app.id)
                    installed && !hasUpdate -> {
                        val launch = pkg.takeIf { it.isNotEmpty() }
                            ?.let { ctx.packageManager.getLaunchIntentForPackage(it) }
                        if (launch != null) ctx.startActivity(launch) else vm.download(app)
                    }
                    else -> vm.download(app)
                }
            }
            .padding(horizontal = if (compact) 16.dp else 22.dp),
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
            fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
    }
}

@Composable
fun RatingLine(app: AppItem, showCount: Boolean = true) {
    val c = LocalMj.current
    val stars = app.stars
    val downloads = app.downloadCount
    if (stars == null && downloads == null) return // category already shown above; never duplicate it
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        if (stars != null) {
            Icon(MjIcons.Star, null, tint = c.tertiary, modifier = Modifier.size(12.dp))
            Text(formatCount(stars.toLong()), color = c.secondary, fontSize = 13.sp)
        }
        if (showCount && downloads != null) {
            if (stars != null) Text("·", color = c.tertiary, fontSize = 13.sp)
            Icon(MjIcons.Download, null, tint = c.tertiary, modifier = Modifier.size(12.dp))
            Text(formatCount(downloads), color = c.secondary, fontSize = 13.sp)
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
    Column(Modifier.padding(horizontal = Mj.Margin).padding(top = 26.dp, bottom = 12.dp)) {
        Text(title, color = c.ink, fontSize = Mj.SectionSize, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
        if (subtitle != null) Text(subtitle, color = c.secondary, fontSize = 14.sp)
    }
}

@Composable
fun LargeTitle(title: String, kicker: String? = null, collapse: Float = 0f, trailing: @Composable (() -> Unit)? = null) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = Mj.Margin).padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (kicker != null) Text(kicker.uppercase(), color = c.secondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Text(title, color = c.ink, fontSize = (Mj.TitleSize.value - 9f * collapse.coerceIn(0f, 1f)).sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, maxLines = 1)
        }
        trailing?.invoke()
    }
}

@Composable
fun ChartRow(vm: MainViewModel, rank: Int?, app: AppItem, onOpen: (AppItem) -> Unit) {
    val c = LocalMj.current
    Row(
        Modifier.fillMaxWidth().pressScale { onOpen(app) }
            .padding(horizontal = Mj.Margin, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) {
            Text("$rank", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(30.dp), textAlign = TextAlign.Start)
        }
        AppArtwork(app, Mj.ArtSize)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.category, color = c.secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RatingLine(app)
        }
        Spacer(Modifier.width(10.dp))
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
            Modifier.fillMaxSize().statusBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(MjIcons.Bag, null, tint = c.tertiary, modifier = Modifier.size(54.dp))
            Spacer(Modifier.height(16.dp))
            Text("No apps loaded", color = c.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(vm.catalogError ?: "Check your connection and try again.",
                color = c.secondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.clip(CircleShape).background(Mj.Red).clickable { vm.loadApps(true) }
                    .padding(horizontal = 26.dp, vertical = 11.dp),
            ) { Text("Try Again", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        }
    }
}
