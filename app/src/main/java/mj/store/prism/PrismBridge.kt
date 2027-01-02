package mj.store.prism

import android.content.Context
import android.os.Build
import android.util.Log
import app.prism.mobile.PrismNative
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Minimal bridge from MJ Store's download contract to Prism's Rust core
 * (`prism-mobile`, UniFFI; MIT — see CREDITS.md and docs/PRISM_BRIDGE.md).
 *
 * Everything Prism-shaped is reached by reflection, on purpose:
 *  - the app compiles and runs before `libprism_mobile.so` and the generated
 *    UniFFI Kotlin bindings (`app.prism.mobile.core.ffi.*`) exist;
 *  - if either is missing, or the core fails to start, [availability] becomes
 *    [Availability.Unavailable] and every download silently uses MJ Store's
 *    existing Kotlin engine (`com.orion.store.platform.Downloads`), unchanged.
 *
 * The only compile-time Prism type is `app.prism.mobile.PrismNative`, whose
 * fully-qualified name is fixed by the JNI symbol in the .so.
 *
 * API surface used (UniFFI names; Rust in `crates/prism-mobile/src`):
 *  - `startPrism(StartConfig, Listener): Prism`            (lib.rs)
 *  - `Prism.setConnection(Connection)`                     (lib.rs / network.rs)
 *  - `Prism.captureOpen(url, WebSession?): Capture`        (downloads.rs)
 *  - `Prism.captureConfirm(CaptureAnswer): Item`  (suspend) (downloads.rs)
 *  - `Prism.captureCancel(id)`                             (downloads.rs)
 *  - `Prism.pauseItems(ids)`                               (downloads.rs)
 *  - `Prism.deleteItems(ids, deleteFiles, permanent)` (suspend, downloads.rs)
 *  - `Prism.details(id): Details?`                         (downloads.rs)
 *  - `Prism.answerMobileData(ids, yes)`                    (lib.rs)
 *  - `Listener.onEvent(Event)`: Progress / Completed / Failed /
 *    ItemsChanged / MobileDataQuestion are consumed, the rest ignored.
 *
 * Records are constructed positionally in Rust field order. That order is
 * pinned by the Prism version we ship; when the bindings land, verify it
 * against the generated `prism_mobile.kt` (docs/PRISM_BRIDGE.md checklist)
 * before enabling the .so in a release.
 */
object PrismBridge {
    private const val TAG = "PrismBridge"
    private const val FFI = "app.prism.mobile.core.ffi"

    /** Prism's Android build targets API 29+ (`mobile/tools/core-android.sh`: min_sdk=29). */
    const val MIN_SDK = 29

    /** ABIs with a shipped libprism_mobile.so (all three MJ Store ABIs, 5.2.0). */
    val SUPPORTED_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")

    /** Kill switch. When false, no load is attempted and everything uses the Kotlin engine. */
    @Volatile var enabled: Boolean = true

    sealed interface Availability {
        data object Unknown : Availability
        data object Starting : Availability
        data object Ready : Availability
        data class Unavailable(val reason: String) : Availability
    }

    private val _availability = MutableStateFlow<Availability>(Availability.Unknown)
    val availability: StateFlow<Availability> = _availability

    sealed interface Outcome {
        /** Prism finished; [file] is at the exact path MJ Store asked for, non-empty. */
        data class Completed(val file: File) : Outcome

        /** Prism did not produce the file. Caller must run the Kotlin engine (unless cancelled). */
        data class Fallback(val reason: String) : Outcome
    }

    /** Progress as MJ Store's `Dl` needs it. [total] is 0 while the size is unknown. */
    fun interface ProgressSink {
        fun onProgress(downloaded: Long, total: Long, speedBytesPerSec: Long, segments: Int)
    }

    /**
     * Why [url] must stay on the Kotlin engine, or null when Prism may take it.
     * Pure, so it is unit-tested without the .so.
     *
     * [hasAuthHeaders]: MJ Store scopes GitHub/GitLab/Codeberg tokens to a host
     * (`AssetAuth`); Prism's `WebSession` carries cookies/UA/referer only, no
     * Authorization header, so token downloads would 404 in Prism.
     */
    fun ineligibleReason(
        url: String,
        hasAuthHeaders: Boolean,
        sdk: Int = Build.VERSION.SDK_INT,
        abis: Array<String> = Build.SUPPORTED_ABIS ?: emptyArray(),
        isEnabled: Boolean = enabled,
    ): String? = when {
        !isEnabled -> "disabled"
        sdk < MIN_SDK -> "sdk $sdk < $MIN_SDK"
        abis.none { it in SUPPORTED_ABIS } -> "no supported ABI in ${abis.toList()}"
        hasAuthHeaders -> "needs auth headers Prism cannot send"
        !url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true) -> "not http(s)"
        else -> null
    }

    // ---- core lifecycle ----------------------------------------------------

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    /** The reflective `Prism` object, once started. One per process (core requirement). */
    @Volatile private var core: Any? = null
    @Volatile private var downloadDir: File? = null

    /** startPrism may be attempted at most once per process, even if it throws part-way. */
    private var startAttempted = false

    /**
     * Starts the core off the main thread if it can be started. Safe to call
     * repeatedly and from anywhere; failures only flip [availability].
     */
    fun warmUp(context: Context, dir: File) {
        val app = context.applicationContext
        synchronized(lock) {
            downloadDir = dir
            if (_availability.value is Availability.Ready ||
                _availability.value is Availability.Starting ||
                _availability.value is Availability.Unavailable
            ) return
            val reason = ineligibleReason("https://example.invalid/", hasAuthHeaders = false)
            if (reason != null) {
                _availability.value = Availability.Unavailable(reason)
                return
            }
            _availability.value = Availability.Starting
        }
        scope.launch { start(app) }
    }

    /** True when the core is ready within [timeoutMs]; starts it first if needed. */
    suspend fun awaitReady(context: Context, dir: File, timeoutMs: Long): Boolean {
        if (_availability.value is Availability.Ready) return true
        warmUp(context, dir)
        if (_availability.value is Availability.Unavailable) return false
        return withTimeoutOrNull(timeoutMs) {
            _availability.first { it is Availability.Ready || it is Availability.Unavailable }
        } is Availability.Ready
    }

    private fun start(app: Context) {
        try {
            synchronized(lock) {
                if (startAttempted) return
                startAttempted = true
            }
            // UnsatisfiedLinkError when jniLibs has no libprism_mobile.so yet.
            PrismNative.load(app)
            // ClassNotFoundException when the generated bindings are not in the APK yet.
            val listenerClass = Class.forName("$FFI.Listener")
            val listener = Proxy.newProxyInstance(
                listenerClass.classLoader, arrayOf(listenerClass),
            ) { _, method, args ->
                if (method.name == "onEvent") args?.firstOrNull()?.let(::onEvent)
                null
            }
            val config = record(
                "$FFI.StartConfig",
                // StartConfig field order (lib.rs): dataDir, cacheDir, downloadDir, toolsDir,
                // os, osVersion, deviceModel, deviceName, tablet, appVersion, locale, appBuild
                File(app.filesDir, "prism-core").apply { mkdirs() }.absolutePath,
                File(app.cacheDir, "prism-core").apply { mkdirs() }.absolutePath,
                (downloadDir ?: app.filesDir).absolutePath,
                app.applicationInfo.nativeLibraryDir ?: "",
                enumValue("$FFI.Os", "ANDROID"),
                "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                Build.MODEL ?: "Android",
                app.resources.configuration.smallestScreenWidthDp >= 600,
                runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: "MJ Store",
                Locale.getDefault().toLanguageTag(),
                runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).longVersionCode.toString()
                }.getOrDefault(""),
            )
            val prism = callStatic(app, "startPrism", config, listener)
                ?: error("startPrism returned null")
            core = prism
            // MJ Store has no metered/Wi-Fi gate of its own: the user tapped
            // download, so tell the core the connection is usable and answer
            // any mobile-data question for our downloads with yes (below).
            runCatching {
                prism.call("setConnection", record("$FFI.Connection", true, false, false, 0L))
            }.onFailure { logW("setConnection failed", it) }
            _availability.value = Availability.Ready
            runCatching { Log.i(TAG, "Prism core ready") }
        } catch (t: Throwable) {
            // Also Errors (UnsatisfiedLinkError, NoClassDefFoundError): a missing
            // or broken .so must degrade to the Kotlin engine, never crash.
            logW("Prism core unavailable, Kotlin engine will be used", t)
            core = null
            _availability.value = Availability.Unavailable(t.javaClass.simpleName + ": " + t.message)
        }
    }

    // ---- downloads ---------------------------------------------------------

    private class Pending(
        val fileName: String,
        val dir: File,
        val sink: ProgressSink,
        val done: CompletableDeferred<Outcome> = CompletableDeferred(),
        @Volatile var prismId: String? = null,
        @Volatile var cancelled: Boolean = false,
        @Volatile var lastProgressAt: Long = System.currentTimeMillis(),
        @Volatile var lastBytes: Long = -1L,
    )

    /** Keyed by MJ file name (for cancel) — Prism ids are mapped in [byPrismId]. */
    private val pending = ConcurrentHashMap<String, Pending>()
    private val byPrismId = ConcurrentHashMap<String, Pending>()

    /**
     * Downloads [url] to `dir/fileName` through Prism. Never throws for a
     * Prism-side problem: it returns [Outcome.Fallback] and the caller runs
     * the Kotlin engine instead. [referer] is MJ Store's `#<page>` fragment,
     * already stripped from [url] by the caller.
     */
    suspend fun download(
        url: String,
        fileName: String,
        dir: File,
        referer: String?,
        sink: ProgressSink,
    ): Outcome {
        val prism = coreForTest ?: core ?: return Outcome.Fallback("core not ready")
        val job = Pending(fileName, dir, sink)
        // One Prism download per file name: a second caller would overwrite the
        // cancel/progress routing of the first and both would fight over the path.
        if (pending.putIfAbsent(fileName, job) != null) {
            return Outcome.Fallback("already downloading $fileName")
        }
        var prismId: String? = null
        try {
            val session = if (referer.isNullOrBlank()) null else record(
                "$FFI.WebSession",
                // WebSession field order (types.rs): cookies, userAgent, referer, private
                null, null, referer, false,
            )
            val capture = withContext(Dispatchers.IO) { prism.call("captureOpen", url, session) }
                ?: return Outcome.Fallback("captureOpen returned null")
            val captureId = capture.getter("getId") as? String
                ?: return Outcome.Fallback("capture has no id")
            if (job.cancelled) {
                runCatching { prism.call("captureCancel", captureId) }
                return Outcome.Fallback("cancelled")
            }
            // Only plain HTTP files: video/torrent captures need Prism's external
            // tools (yt-dlp/ffmpeg), which MJ Store does not ship.
            val kind = (capture.getter("getKind") as? Enum<*>)?.name
            if (kind != null && kind != "HTTP") {
                runCatching { prism.call("captureCancel", captureId) }
                return Outcome.Fallback("capture kind $kind")
            }
            byPrismId[captureId] = job
            val answer = record(
                "$FFI.CaptureAnswer",
                // CaptureAnswer field order (types.rs): id, fileName, saveDir, category,
                // description, start, username, password, rememberDir, conflict,
                // wifiOnly, extract, overMobile
                captureId,
                fileName,
                dir.absolutePath,
                null, // category: none, saveDir is explicit
                null, // description
                sealedObject("$FFI.Start", "Now"),
                null, // username
                null, // password
                false, // rememberDir
                enumValue("$FFI.Conflict", "OVERWRITE"),
                false, // wifiOnly: user already chose to download
                false, // extract: never unpack an APK/ZIP behind MJ Store's back
                true, // overMobile: the tap in MJ Store is the yes
            )
            val item = callSuspend(prism, "captureConfirm", answer)
                ?: return Outcome.Fallback("captureConfirm returned null")
            prismId = item.getter("getId") as? String
                ?: return Outcome.Fallback("item has no id")
            job.prismId = prismId
            if (job.cancelled) {
                // Cancel landed while captureConfirm was in flight and cancel()
                // had no item id to pause yet: stop it now, delete the partial.
                withTimeoutOrNull(DELETE_TIMEOUT_MS) {
                    runCatching { cancelItem(prism, prismId) }
                }
                return Outcome.Fallback("cancelled")
            }
            byPrismId[prismId] = job
            // A tiny file may already be done before the first event is seen.
            itemStatus(item)?.let { status ->
                if (status == "COMPLETED") finishFromItem(job, item, dir)
                if (status == "FAILED") job.done.complete(Outcome.Fallback("prism failed"))
            }
            // Events drive progress/completion; this poller is the safety net for
            // a missed event and the stall watchdog (Prism retries internally, so
            // only a long silence means hand over to the Kotlin engine).
            val poller = scope.launch {
                while (!job.done.isCompleted) {
                    delay(pollMs)
                    if (job.done.isCompleted) break
                    val details = runCatching { prism.call("details", prismId) }.getOrNull()
                    val polledItem = details?.getter("getItem")
                    val progress = details?.getter("getProgress")
                    if (progress != null) emitProgress(job, progress)
                    if (polledItem != null) when (itemStatus(polledItem)) {
                        "COMPLETED" -> finishFromItem(job, polledItem, dir)
                        "FAILED" -> job.done.complete(Outcome.Fallback("prism failed"))
                    }
                    if (!job.done.isCompleted &&
                        System.currentTimeMillis() - job.lastProgressAt > stallMs
                    ) {
                        job.done.complete(Outcome.Fallback("prism stalled"))
                    }
                }
            }
            val outcome = try {
                job.done.await()
            } finally {
                poller.cancel()
            }
            when (outcome) {
                is Outcome.Completed -> {
                    // File is MJ Store's now; drop Prism's list entry, keep the file.
                    scope.launch { runCatching { deleteItem(prism, prismId, deleteFiles = false) } }
                }
                is Outcome.Fallback -> {
                    // Remove Prism's partial file BEFORE the Kotlin engine writes
                    // the same name, so the two never fight over one path.
                    withTimeoutOrNull(DELETE_TIMEOUT_MS) {
                        runCatching { deleteItem(prism, prismId, deleteFiles = true) }
                    }
                }
            }
            return outcome
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) {
                prismId?.let { id -> scope.launch { runCatching { cancelItem(prism, id) } } }
                throw t
            }
            logW("Prism download of $fileName failed, falling back", t)
            prismId?.let { id ->
                withTimeoutOrNull(DELETE_TIMEOUT_MS) {
                    runCatching { deleteItem(prism, id, deleteFiles = true) }
                }
            }
            return Outcome.Fallback(t.javaClass.simpleName + ": " + t.message)
        } finally {
            pending.remove(fileName, job)
            byPrismId.entries.removeIf { it.value === job }
        }
    }

    /** Cancels the Prism download for MJ [fileName], if one is running. No-op otherwise. */
    fun cancel(fileName: String) {
        val job = pending[fileName] ?: return
        job.cancelled = true
        val prism = coreForTest ?: core
        val id = job.prismId
        if (prism != null && id != null) {
            scope.launch { runCatching { cancelItem(prism, id) } }
        }
        // The caller checks its own cancelled set before falling back, so this
        // completion cannot restart the download on the Kotlin engine.
        job.done.complete(Outcome.Fallback("cancelled"))
    }

    private suspend fun cancelItem(prism: Any, id: String) {
        runCatching { prism.call("pauseItems", listOf(id)) }
        deleteItem(prism, id, deleteFiles = true)
    }

    private suspend fun deleteItem(prism: Any, id: String, deleteFiles: Boolean) {
        callSuspend(prism, "deleteItems", listOf(id), deleteFiles, true)
    }

    /** Moves Prism's finished file to the exact MJ path (Prism may have renamed it). */
    private fun finishFromItem(job: Pending, item: Any, dir: File) {
        if (job.done.isCompleted) return
        val target = File(dir, job.fileName)
        val path = item.getter("getPath") as? String
        val source = path?.let(::File)?.takeIf { it.isFile && it.length() > 0 }
            ?: target.takeIf { it.isFile && it.length() > 0 }
        if (source == null) {
            job.done.complete(Outcome.Fallback("prism completed but file missing at $path"))
            return
        }
        val ok = source.absolutePath == target.absolutePath || runCatching {
            target.delete()
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = true)
                source.delete()
            }
            target.isFile && target.length() > 0
        }.getOrDefault(false)
        job.done.complete(
            if (ok) Outcome.Completed(target)
            else Outcome.Fallback("could not move ${source.path} to ${target.path}"),
        )
    }

    private fun itemStatus(item: Any): String? =
        (item.getter("getStatus") as? Enum<*>)?.name

    private fun emitProgress(job: Pending, progress: Any) {
        val downloaded = unsignedLong(progress.getter("getDownloaded")) ?: return
        val total = unsignedLong(progress.getter("getSize")) ?: 0L
        val speed = unsignedLong(progress.getter("getSpeed")) ?: 0L
        val connections = unsignedLong(progress.getter("getConnections"))?.toInt() ?: 0
        if (downloaded != job.lastBytes) {
            job.lastBytes = downloaded
            job.lastProgressAt = System.currentTimeMillis()
        }
        runCatching { job.sink.onProgress(downloaded, total, speed, connections) }
    }

    /** `Listener.onEvent`, called on a Prism background thread: hand over, never block. */
    private fun onEvent(event: Any) {
        try {
            when (event.javaClass.simpleName) {
                "Progress" -> (event.getter("getItems") as? List<*>)?.forEach { p ->
                    if (p == null) return@forEach
                    val id = p.getter("getId") as? String ?: return@forEach
                    byPrismId[id]?.let { emitProgress(it, p) }
                }
                "Completed" -> event.getter("getItem")?.let { item ->
                    val id = item.getter("getId") as? String ?: return@let
                    val job = byPrismId[id] ?: return@let
                    scope.launch { finishFromItem(job, item, job.dir) }
                }
                "Failed" -> event.getter("getItem")?.let { item ->
                    val id = item.getter("getId") as? String ?: return@let
                    byPrismId[id]?.done?.complete(Outcome.Fallback("prism failed"))
                }
                "ItemsChanged" -> (event.getter("getItems") as? List<*>)?.forEach { item ->
                    if (item == null) return@forEach
                    val id = item.getter("getId") as? String ?: return@forEach
                    val job = byPrismId[id] ?: return@forEach
                    when (itemStatus(item)) {
                        "COMPLETED" -> scope.launch { finishFromItem(job, item, job.dir) }
                        "FAILED" -> job.done.complete(Outcome.Fallback("prism failed"))
                    }
                }
                "MobileDataQuestion" -> {
                    val ids = (event.getter("getIds") as? List<*>)
                        ?.filterIsInstance<String>()?.filter { byPrismId.containsKey(it) }
                    val prism = core
                    if (!ids.isNullOrEmpty() && prism != null) {
                        scope.launch {
                            runCatching { prism.call("answerMobileData", ids, true) }
                        }
                    }
                }
                // Reload / Activity / HoldsChanged / ... : the poller covers us.
                else -> Unit
            }
        } catch (t: Throwable) {
            logW("ignoring Prism event ${event.javaClass.simpleName}", t)
        }
    }

    private const val DELETE_TIMEOUT_MS = 10_000L

    // Test seams (v5.3): unit tests inject a fake reflective core backed by a
    // local HTTP server (PrismDownloadTest) — the real .so is Android-only and
    // cannot load on the JVM. Production code never sets these.
    @Volatile internal var coreForTest: Any? = null
    @Volatile internal var pollMs: Long = 2_000L
    @Volatile internal var stallMs: Long = 180_000L

    private fun logW(message: String, t: Throwable) {
        runCatching { Log.w(TAG, message, t) }
    }

    // ---- reflection helpers --------------------------------------------------

    private fun Any.getter(name: String): Any? = runCatching {
        // Unsigned fields compile to name-mangled getters in the bindings
        // (Progress.getDownloaded-s-VKNKU, getSize-6VbMDqA,
        // getConnections-pVg5ArA), so match the mangled suffix too. Without
        // this, progress never fires and the stall watchdog kills downloads.
        javaClass.methods.firstOrNull {
            it.parameterCount == 0 && (it.name == name || it.name.startsWith("$name-"))
        }?.invoke(this)
    }.getOrNull()

    private fun Any.call(name: String, vararg args: Any?): Any? {
        val method = javaClass.methods.firstOrNull {
            it.name == name && it.parameterCount == args.size
        } ?: error("no method $name/${args.size} on ${javaClass.name}")
        return try {
            method.invoke(this, *coerce(method, args))
        } catch (e: InvocationTargetException) {
            throw e.cause ?: e
        }
    }

    /** Invokes a UniFFI `suspend` function reflectively (extra Continuation parameter). */
    private suspend fun callSuspend(target: Any, name: String, vararg args: Any?): Any? =
        suspendCancellableCoroutine { cont ->
            val method = target.javaClass.methods.firstOrNull {
                it.name == name && it.parameterCount == args.size + 1
            }
            if (method == null) {
                cont.resumeWithException(IllegalStateException("no suspend method $name on ${target.javaClass.name}"))
                return@suspendCancellableCoroutine
            }
            try {
                val result = method.invoke(target, *coerce(method, args), cont)
                // COROUTINE_SUSPENDED means the continuation will be resumed later;
                // anything else is the immediate result (Unit, Item, Boolean, ...).
                val suspended = (result as? Enum<*>)?.name == "COROUTINE_SUSPENDED"
                if (!suspended && cont.isActive) cont.resume(result)
            } catch (e: InvocationTargetException) {
                if (cont.isActive) cont.resumeWithException(e.cause ?: e)
            } catch (t: Throwable) {
                if (cont.isActive) cont.resumeWithException(t)
            }
        }

    /** Top-level UniFFI functions live on a generated file-facade class; find it. */
    private fun callStatic(app: Context, name: String, vararg args: Any?): Any? {
        val candidates = listOf(
            "$FFI.Prism_mobileKt", "$FFI.PrismMobileKt", "$FFI.PrismKt", "$FFI.LibKt",
        )
        for (candidate in candidates) {
            val cls = runCatching { Class.forName(candidate) }.getOrNull() ?: continue
            val method = cls.methods.firstOrNull {
                it.name == name && it.parameterCount == args.size
            } ?: continue
            return try {
                method.invoke(null, *coerce(method, args))
            } catch (e: InvocationTargetException) {
                throw e.cause ?: e
            }
        }
        // Fallback: scan the APK's dex entries for the facade in the ffi package.
        val dex = dalvik.system.DexFile(app.packageCodePath)
        try {
            val entries = dex.entries()
            while (entries.hasMoreElements()) {
                val className = entries.nextElement()
                if (!className.startsWith("$FFI.")) continue
                val cls = runCatching { Class.forName(className) }.getOrNull() ?: continue
                val method = cls.methods.firstOrNull {
                    it.name == name && it.parameterCount == args.size &&
                        java.lang.reflect.Modifier.isStatic(it.modifiers)
                } ?: continue
                return try {
                    method.invoke(null, *coerce(method, args))
                } catch (e: InvocationTargetException) {
                    throw e.cause ?: e
                }
            }
        } finally {
            runCatching { dex.close() }
        }
        error("no static $name in $FFI (bindings missing or facade renamed)")
    }

    /**
     * UniFFI unsigned values: non-null ULong/UInt erase to long/int (boxed as
     * Number by reflection), but a nullable ULong? (Progress.size) boxes as a
     * kotlin.ULong object, which is not a Number. Parse that shape too.
     */
    private fun unsignedLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        null -> null
        else -> value.toString().toLongOrNull()
    }

    /** Constructs a UniFFI record positionally, in Rust field order. */
    private fun record(className: String, vararg args: Any?): Any {
        val cls = Class.forName(className)
        // Constructor shapes in the generated bindings (verified against
        // prism_mobile.kt compiled output):
        //  - records with default fields (all four we build) also get a
        //    synthetic default-args constructor (fields + mask int +
        //    DefaultConstructorMarker) that must not be picked;
        //  - Connection's primary constructor is private because its `link`
        //    field is a ULong value class; Kotlin instead exposes a public
        //    synthetic (fields + DefaultConstructorMarker) constructor.
        // So: declared constructors, exact field count first (setAccessible
        // for the private primary), else fields+marker with a null marker.
        val marker = "kotlin.jvm.internal.DefaultConstructorMarker"
        val candidates = cls.declaredConstructors.filter { c ->
            val types = c.parameterTypes
            !(types.size >= 2 && types[types.size - 2] == Integer.TYPE &&
                types[types.size - 1].name == marker)
        }
        val exact = candidates.firstOrNull { it.parameterCount == args.size }
        val withMarker = candidates.firstOrNull {
            it.parameterCount == args.size + 1 && it.parameterTypes.last().name == marker
        }
        val ctor = exact ?: withMarker ?: error(
            "$className has no ${args.size}-field constructor " +
                "(found ${candidates.map { it.parameterCount }}) — " +
                "Prism API changed; update PrismBridge (docs/PRISM_BRIDGE.md)",
        )
        ctor.isAccessible = true
        val values = if (ctor === withMarker) arrayOf(*args, null) else args
        return try {
            ctor.newInstance(*coerceTypes(ctor.parameterTypes, values))
        } catch (e: InvocationTargetException) {
            throw e.cause ?: e
        }
    }

    private fun enumValue(className: String, value: String): Any {
        val cls = Class.forName(className)
        return cls.getField(value).get(null) ?: error("no $className.$value")
    }

    /** UniFFI sealed-class variant with no fields, e.g. `Start.Now` (an object). */
    private fun sealedObject(className: String, variant: String): Any {
        val cls = Class.forName("$className\$$variant")
        return cls.getField("INSTANCE").get(null) ?: error("no $className.$variant instance")
    }

    private fun coerce(method: Method, args: Array<out Any?>): Array<Any?> =
        coerceTypes(method.parameterTypes, args)

    /** ULong/UInt erase to long/int; widen Numbers to the declared parameter type. */
    private fun coerceTypes(types: Array<Class<*>>, args: Array<out Any?>): Array<Any?> =
        Array(args.size) { i ->
            val value = args[i]
            val type = types.getOrNull(i)
            when {
                value is Number && type == java.lang.Long.TYPE -> value.toLong()
                value is Number && type == Integer.TYPE -> value.toInt()
                value is Number && type == java.lang.Double.TYPE -> value.toDouble()
                else -> value
            }
        }
}
