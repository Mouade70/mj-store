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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import mj.store.data.MjSources

/**
 * Extra catalog sources (v3.2.0): Guardian Project + microG by default,
 * IzzyOnDroid opt-in. Fetched from their real F-Droid index-v2 feeds,
 * cached on disk, merged into every catalog screen de-duplicated by
 * package name against the main catalog.
 */
object MjExtraApps {
    var apps by mutableStateOf<List<AppItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    private var loadedFor: Set<String>? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refresh(vm: MainViewModel, force: Boolean = false) {
        val enabled = vm.s.mjSources
        if (!force && loadedFor == enabled) return
        loadedFor = enabled
        if (enabled.isEmpty()) { apps = emptyList(); return }
        loading = true
        val ctx = vm.getApplication<android.app.Application>()
        scope.launch {
            val cache = File(ctx.filesDir, "mj-extra-apps.json")
            if (apps.isEmpty() && cache.exists()) {
                runCatching {
                    val cached = json.decodeFromString(ListSerializer(AppItem.serializer()), cache.readText())
                    withContext(Dispatchers.Main) {
                        apps = MjSources.dedupe(cached.filter { it.id.split(":").getOrNull(1) in enabled }, vm.d.apps)
                    }
                }
            }
            val fetched = runCatching { MjSources.fetchEnabled(enabled, vm.d.apps) }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                runCatching {
                    cache.writeText(json.encodeToString(ListSerializer(AppItem.serializer()), fetched))
                }
                withContext(Dispatchers.Main) { apps = fetched }
            }
            withContext(Dispatchers.Main) { loading = false }
        }
    }
}
