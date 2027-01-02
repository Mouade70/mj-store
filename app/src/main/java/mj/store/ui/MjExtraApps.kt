package mj.store.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.orion.store.data.AppItem
import com.orion.store.data.json
import com.orion.store.ui.MainViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import mj.store.data.MjExtraSources
import mj.store.data.MjSources

/** Health of one extra catalog source, shown under its Settings toggle. */
enum class MjSourceHealthKind { OFF, LOADING, OK, EMPTY, CACHED, ERROR, SKIPPED }

data class MjSourceHealth(
    val kind: MjSourceHealthKind,
    /** Apps this source currently contributes (before de-duplication). */
    val appCount: Int = 0,
    val checkedAtMs: Long = 0L,
    /** Short failure/skip reason for ERROR/SKIPPED, empty otherwise. */
    val message: String = "",
) {
    /** One-line status for Settings, e.g. "Working · 1 app" or "Failed · HTTP 503 · showing cached". */
    fun label(): String = when (kind) {
        MjSourceHealthKind.OFF -> "Off"
        MjSourceHealthKind.LOADING -> "Loading…"
        MjSourceHealthKind.OK -> "Working · $appCount ${if (appCount == 1) "app" else "apps"}"
        MjSourceHealthKind.EMPTY -> "Reached, but no apps listed"
        MjSourceHealthKind.CACHED -> "Cached · $appCount ${if (appCount == 1) "app" else "apps"}"
        MjSourceHealthKind.ERROR ->
            "Failed${if (message.isNotBlank()) " · $message" else ""}" +
                if (appCount > 0) " · showing $appCount cached" else ""
        MjSourceHealthKind.SKIPPED -> message.ifBlank { "Skipped" }
    }
}

/**
 * Extra catalog sources: Guardian Project, microG and the light official
 * project repos (Bitwarden, Briar, NewPipe, Molly) by default; IzzyOnDroid,
 * F-Droid main, KDE and SimpleX opt-in from Settings. Fetched from their real
 * F-Droid index-v2 feeds, cached on disk, merged into every catalog screen
 * de-duplicated by package name against the main catalog (main catalog wins,
 * then [MjExtraSources.ORDERED] priority).
 *
 * Each source is fetched independently: one broken repo never sinks the rest,
 * its last cached apps stay visible, and [health] records what happened so
 * Settings can show real per-source status instead of a silent empty list.
 * Large indexes (IzzyOnDroid, F-Droid main) respect the Wi-Fi-only setting.
 * Every index is signature-verified against its pinned repo fingerprint
 * (v5.3); a verification failure is a source error, cached apps stay visible.
 */
object MjExtraApps {
    var apps by mutableStateOf<List<AppItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var health by mutableStateOf<Map<String, MjSourceHealth>>(emptyMap())
        private set

    private var loadedFor: Set<String>? = null
    private var generation = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun healthOf(id: String, enabled: Boolean): MjSourceHealth =
        health[id] ?: MjSourceHealth(if (enabled) MjSourceHealthKind.LOADING else MjSourceHealthKind.OFF)

    fun refresh(vm: MainViewModel, force: Boolean = false) {
        val enabled = vm.s.mjSources
        if (!force && loadedFor == enabled) return
        loadedFor = enabled
        val gen = ++generation
        val sources = MjExtraSources.ORDERED.filter { it.id in enabled }
        if (sources.isEmpty()) {
            apps = emptyList()
            health = MjExtraSources.ORDERED.associate { it.id to MjSourceHealth(MjSourceHealthKind.OFF) }
            loading = false
            return
        }
        loading = true
        health = MjExtraSources.ORDERED.associate {
            it.id to MjSourceHealth(
                if (it.id in enabled) MjSourceHealthKind.LOADING else MjSourceHealthKind.OFF,
                appCount = health[it.id]?.appCount ?: 0,
            )
        }
        val ctx = vm.getApplication<android.app.Application>()
        val wifiOnly = vm.s.wifiOnly
        val onWifi = runCatching { vm.onWifi() }.getOrDefault(false)
        scope.launch {
            val cache = File(ctx.filesDir, "mj-extra-apps.json")
            val cachedBySource: Map<String, List<AppItem>> = if (cache.exists()) {
                runCatching {
                    json.decodeFromString(ListSerializer(AppItem.serializer()), cache.readText())
                        .groupBy { it.id.split(":").getOrNull(1).orEmpty() }
                }.getOrDefault(emptyMap())
            } else emptyMap()

            // Paint from cache first so a cold start never waits on the network.
            if (apps.isEmpty() && cachedBySource.isNotEmpty()) {
                val cachedApps = sources.flatMap { cachedBySource[it.id].orEmpty() }
                if (cachedApps.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (gen == generation) {
                            apps = MjSources.dedupe(cachedApps, vm.d.apps)
                            health = health + sources.associate {
                                it.id to MjSourceHealth(
                                    MjSourceHealthKind.CACHED,
                                    appCount = cachedBySource[it.id]?.size ?: 0,
                                )
                            }
                        }
                    }
                }
            }

            val results = coroutineScope {
                sources.map { source ->
                    async {
                        if (wifiOnly && !onWifi && MjExtraSources.isLargeIndex(source.id)) {
                            source to Result.failure<List<AppItem>>(
                                SkippedException("Large index · waiting for Wi-Fi (Wi-Fi only is on)"),
                            )
                        } else {
                            source to runCatching {
                                // Signature-verified fetch; device ABIs/SDK so
                                // per-ABI repos (KDE, SimpleX) only offer
                                // builds this phone can actually install.
                                MjSources.fetch(
                                    source,
                                    abis = android.os.Build.SUPPORTED_ABIS?.toList().orEmpty(),
                                    sdkInt = android.os.Build.VERSION.SDK_INT,
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            if (gen != generation) return@launch // a newer toggle/refresh superseded this one

            val now = System.currentTimeMillis()
            val perSource = LinkedHashMap<String, List<AppItem>>()
            val newHealth = health.toMutableMap()
            for ((source, result) in results) {
                val cached = cachedBySource[source.id].orEmpty()
                result.fold(
                    onSuccess = { fetched ->
                        // An index that parses to nothing is a sick source, not a
                        // reason to drop apps the user already sees: keep cache.
                        if (fetched.isEmpty() && cached.isNotEmpty()) {
                            perSource[source.id] = cached
                            newHealth[source.id] = MjSourceHealth(MjSourceHealthKind.EMPTY, cached.size, now)
                        } else {
                            perSource[source.id] = fetched
                            newHealth[source.id] = MjSourceHealth(
                                if (fetched.isEmpty()) MjSourceHealthKind.EMPTY else MjSourceHealthKind.OK,
                                fetched.size, now,
                            )
                        }
                    },
                    onFailure = { e ->
                        perSource[source.id] = cached
                        newHealth[source.id] = if (e is SkippedException) {
                            MjSourceHealth(MjSourceHealthKind.SKIPPED, cached.size, now, e.message.orEmpty())
                        } else {
                            MjSourceHealth(MjSourceHealthKind.ERROR, cached.size, now, shortReason(e))
                        }
                    },
                )
            }

            val merged = MjSources.dedupe(sources.flatMap { perSource[it.id].orEmpty() }, vm.d.apps)
            // Persist the union (enabled sources only) so the next cold start
            // paints instantly and a failed source keeps its last good apps.
            runCatching {
                cache.writeText(
                    json.encodeToString(
                        ListSerializer(AppItem.serializer()),
                        sources.flatMap { perSource[it.id].orEmpty() },
                    ),
                )
            }
            withContext(Dispatchers.Main) {
                if (gen == generation) {
                    apps = merged
                    health = newHealth
                    loading = false
                }
            }
        }
    }

    private class SkippedException(message: String) : Exception(message)

    private fun shortReason(e: Throwable): String {
        val msg = e.message?.trim().orEmpty()
        // MjSources.fetch failures read like "NewPipe index: HTTP 503" — the
        // source name is already the row title, keep only the tail.
        val tail = msg.substringAfter(": ", msg)
        return tail.take(60).ifBlank { e.javaClass.simpleName }
    }
}
