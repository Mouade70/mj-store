package com.orion.store.platform

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Environment
import android.os.PowerManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.orion.store.R
import com.orion.store.data.Net
import com.orion.store.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.orion.store.data.HostTokens
import com.orion.store.data.OrbitApp
import com.orion.store.data.OrbitSource
import com.orion.store.data.Orbit
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class DlStatus { RUNNING, SUCCESSFUL, FAILED }

/**
 * The one place download percent is computed (v5.3). Percent is an Int in
 * 0..100 everywhere in the engine ([Dl.progress]); the UI must never
 * re-derive it from a fraction or multiply it again.
 *
 * Root causes this guards, all seen in the wild:
 *  - segment aggregation double-counting: a work-stealing split, a resumed
 *    segment whose `got` outlives its shrunken range, or Prism reporting
 *    bytes fetched (retries included) instead of bytes in the file can make
 *    the summed bytes exceed the file size -> 140%, 5000% labels;
 *  - unknown total (no Content-Length) producing -1;
 *  - downloaded > total from a server that changed the file mid-download.
 * Every path clamps here instead of trusting its inputs.
 */
object DownloadProgress {
    /** Percent in 0..100; 0 while the total is unknown. Never negative, never over 100. */
    fun percent(downloaded: Long, total: Long): Int =
        if (total <= 0L) 0 else (downloaded.coerceIn(0L, total) * 100 / total).toInt()

    /** [percent] for a value that is already a percent (engine -> UI hand-off). */
    fun clampPercent(percent: Int): Int = percent.coerceIn(0, 100)
    fun clampPercent(percent: Float): Float =
        if (percent.isNaN()) 0f else percent.coerceIn(0f, 100f)

    /** Bar fill fraction 0f..1f from a 0..100 percent. */
    fun fraction(percent: Float): Float = clampPercent(percent) / 100f

    /**
     * Bytes actually in the file from per-segment (start, end, got) triples:
     * each segment contributes at most its own range length, and the sum at
     * most [total] — overlapping/stolen/resumed segments cannot double-count.
     */
    fun aggregateSegments(segments: List<Triple<Long, Long, Long>>, total: Long): Long {
        if (total <= 0L) return 0L
        var sum = 0L
        for ((start, end, got) in segments) {
            val len = (end - start + 1).coerceAtLeast(0L)
            sum += got.coerceIn(0L, len)
            if (sum >= total) return total
        }
        return sum.coerceAtMost(total)
    }
}
data class Dl(
    val fileName: String,
    val progress: Int = 0,
    val status: DlStatus = DlStatus.RUNNING,
    /** Started, but still waiting for a free download slot. */
    val queued: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    /** Smoothed transfer rate in bytes per second. 0 while queued, stalled, finished or failed. */
    val speedBytesPerSec: Long = 0L,
    /** Parallel range segments in use: 8-16 for a split download, 1 for a plain stream, 0 before it starts. */
    val segments: Int = 0,
)

/** Download engine ported from AppTrackerPlugin.DownloadTask: Range resume, 3 retries, html/4xx fail fast, .tmp then rename.
 *  Big files from servers that take ranges come down over many connections at once: CDNs like GitHub's cap speed per connection.
 *  The split path is a clean-room, Prism-style engine written in Kotlin: adaptive 8-16 segments by file size,
 *  work-stealing segment splits, and segment state persisted on disk so a download resumes after the process dies.
 *  See docs/PRISM_ENGINE.md.
 *
 *  When Prism's Rust core (`libprism_mobile.so` + UniFFI bindings) is present in the APK, eligible downloads
 *  go through it first via `mj.store.prism.PrismBridge`; any Prism failure falls back to this Kotlin engine,
 *  which stays the engine of record for auth-token, urgent and pre-API-29 downloads. See docs/PRISM_BRIDGE.md. */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val calls = ConcurrentHashMap<String, Call>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()
    private lateinit var app: Context
    private var wake: PowerManager.WakeLock? = null
    private val client by lazy {
        Net.client.newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).connectTimeout(30, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
            .addNetworkInterceptor(AssetAuthGuard()).build()
    }
    /** HTTP/2 would multiplex the parts onto one connection, which is exactly the cap being dodged. */
    private val h1 by lazy { client.newBuilder().protocols(listOf(Protocol.HTTP_1_1)).build() }
    private const val MIN_SEGMENTS = 8
    private const val MAX_SEGMENTS = 16
    private const val MIN_SPLIT = 4L shl 20
    /** A segment is only split for a thief when both halves stay at least this big. */
    private const val MIN_STEAL = 512L shl 10

    /** How many parallel range segments a file of [total] bytes gets: bigger files, more connections, capped so a
     *  segment never starts smaller than [MIN_STEAL]. 1 means "do not split, use one plain stream". */
    internal fun segmentsFor(total: Long): Int = when {
        total < MIN_SPLIT -> 1
        total < 16L shl 20 -> MIN_SEGMENTS
        total < 64L shl 20 -> 10
        total < 256L shl 20 -> 12
        total < 1L shl 30 -> 14
        else -> MAX_SEGMENTS
    }.coerceAtMost((total / MIN_STEAL).toInt().coerceAtLeast(1))
    val state = MutableStateFlow<Map<String, Dl>>(emptyMap())
    private val gate = DownloadGate(Settings().maxDownloads)
    /** How many downloads run at once. The others wait for their turn. */
    var limit by gate::limit
    private enum class R { OK, RETRY, FATAL }

    private enum class SegState { QUEUED, ACTIVE, DONE, FAILED }

    /** One byte range of a split download. [got] counts bytes written to disk from [start]; it only ever grows, and
     *  only under [Parts.lock] after the write, so persisted state never claims bytes that are not in the file.
     *  [end] shrinks when an idle worker steals the tail (see [Parts.claim]); the owner notices on its next read. */
    private class Seg(val start: Long, @Volatile var end: Long, initialGot: Long) {
        val got = AtomicLong(initialGot)
        var state = SegState.QUEUED // guarded by Parts.lock
        fun next() = start + got.get()
        fun remaining() = (end - next() + 1).coerceAtLeast(0)
        fun complete() = next() > end
    }

    /** A file coming down in segments and how far each one got. It stays after a failed download, and its state is
     *  persisted next to the data file (see [saveParts]), so the next try - even after Orion was killed - fetches
     *  only what is missing. */
    private class Parts(val url: String, val tag: String?, val total: Long, initial: List<Seg>) {
        val lock = Any()
        private val segs = initial.sortedBy { it.start }.toMutableList() // guarded by lock
        /** Segment layout or progress changed since the last [saveParts]. */
        @Volatile var dirty = false
        fun done(): Long = synchronized(lock) {
            DownloadProgress.aggregateSegments(segs.map { Triple(it.start, it.end, it.got.get()) }, total)
        }
        fun segmentCount(): Int = synchronized(lock) { segs.size }
        fun snapshot(): List<Triple<Long, Long, Long>> = synchronized(lock) { segs.map { Triple(it.start, it.end, it.got.get()) } }
        /** Whether the server still has the same file. Without a tag to tell, the link has to be the same one. */
        fun fits(url: String, tag: String?, total: Long) = total == this.total && tag == this.tag && (tag != null || url == this.url)
        /** A new split() session: unfinished segments queue up again, finished ones stay finished. */
        fun beginSession() = synchronized(lock) { segs.forEach { it.state = if (it.complete()) SegState.DONE else SegState.QUEUED } }
        fun finish(seg: Seg) = synchronized(lock) { seg.state = if (seg.complete()) SegState.DONE else SegState.FAILED }

        /** The next segment for an idle worker, or null when there is nothing worth taking. Queued segments go first;
         *  when none are left, the worker steals the second half of the largest still-running segment (dynamic
         *  splitting), so one slow connection cannot hold up the tail of the file. The victim keeps its first half:
         *  its [Seg.end] shrinks under the lock, and because writes are accounted under the same lock, no byte is
         *  ever written or counted twice - at most one read buffer the victim already fetched past the split point
         *  is discarded and re-fetched by the thief. Returning null is safe: remaining only shrinks, so a segment
         *  that is not worth stealing now never becomes worth stealing later, and owners always finish their own. */
        fun claim(): Seg? = synchronized(lock) {
            segs.firstOrNull { it.state == SegState.QUEUED && !it.complete() }?.let { it.state = SegState.ACTIVE; return@synchronized it }
            val victim = segs.filter { it.state == SegState.ACTIVE }.maxByOrNull { it.remaining() } ?: return@synchronized null
            val rem = victim.remaining()
            if (rem < 2 * MIN_STEAL) return@synchronized null
            val splitAt = victim.next() + rem / 2
            val stolen = Seg(splitAt, victim.end, 0).apply { state = SegState.ACTIVE }
            victim.end = splitAt - 1
            dirty = true
            segs.add(segs.indexOfFirst { it.start > splitAt }.takeIf { it >= 0 } ?: segs.size, stolen)
            stolen
        }

        companion object {
            /** Equal segments across the whole file; the last one takes the remainder. */
            fun fresh(url: String, tag: String?, total: Long): Parts {
                val n = segmentsFor(total); val step = total / n
                return Parts(url, tag, total, (0 until n).map { i -> Seg(i * step, if (i == n - 1) total - 1 else (i + 1) * step - 1, 0) })
            }
        }
    }
    private val parts = ConcurrentHashMap<String, Parts>()
    private fun partsFile(name: String) = File(dir(), "$name.parts")
    private fun partsStateFile(name: String) = File(dir(), "$name.parts.state")

    /** The on-disk form of [Parts]: which file it belongs to and how far each segment got, as
     *  (start, end, got) triples covering [0, total) with no gaps or overlaps. The link is hashed, as in [Origin]. */
    internal data class PartsState(val total: Long, val tag: String?, val linkHash: String, val segments: List<Triple<Long, Long, Long>>)

    internal fun encodePartsState(s: PartsState): String = buildString {
        appendLine("mj-prism-1"); appendLine(s.total); appendLine(s.tag.orEmpty()); appendLine(s.linkHash)
        s.segments.forEach { appendLine("${it.first} ${it.second} ${it.third}") }
    }

    /** Null for anything malformed: a state file that does not describe one contiguous file is never trusted. */
    internal fun decodePartsState(text: String): PartsState? = runCatching {
        val lines = text.trimEnd('\n', '\r').lines()
        if (lines.size < 5 || lines[0] != "mj-prism-1") return@runCatching null
        val total = lines[1].toLong()
        if (total < MIN_SPLIT) return@runCatching null
        val tag = lines[2].ifEmpty { null }
        val linkHash = lines[3]
        if (linkHash.length != 64 || linkHash.any { it !in '0'..'9' && it !in 'a'..'f' }) return@runCatching null
        val segs = lines.drop(4).map { line ->
            val f = line.split(' ')
            if (f.size != 3) return@runCatching null
            Triple(f[0].toLong(), f[1].toLong(), f[2].toLong())
        }
        if (segs.isEmpty() || segs.size > 100_000) return@runCatching null
        var expect = 0L
        for ((start, end, got) in segs) {
            if (start != expect || end < start || end >= total || got < 0 || got > end - start + 1) return@runCatching null
            expect = end + 1
        }
        if (expect != total) return@runCatching null
        PartsState(total, tag, linkHash, segs)
    }.getOrNull()

    /** Persists segment state so resume survives process death. The snapshot is taken before the data file is
     *  synced, so the state never claims bytes that were not already written when it was taken. */
    private fun saveParts(name: String, file: Parts) {
        try {
            val snap = file.snapshot()
            file.dirty = false // writes after the snapshot set it again and are saved next time
            RandomAccessFile(partsFile(name), "rw").use { it.fd.sync() }
            val text = encodePartsState(PartsState(file.total, file.tag, Origin.linkId(file.url), snap))
            val tmp = File(dir(), "$name.parts.state.tmp")
            java.io.FileOutputStream(tmp).use { it.write(text.toByteArray()); it.channel.force(true) }
            if (!tmp.renameTo(partsStateFile(name))) { tmp.copyTo(partsStateFile(name), overwrite = true); tmp.delete() }
        } catch (e: Exception) {
            file.dirty = true // try again on the next tick / exit
        }
    }

    /** Segment state left by an earlier run, but only when it still describes the file the server has now
     *  (same total, same tag, or - with no tag to tell - the same link) and the data file is intact. */
    private fun loadParts(name: String, url: String, tag: String?, total: Long): Parts? {
        if (partsFile(name).length() != total) return null
        val s = decodePartsState(runCatching { partsStateFile(name).readText() }.getOrDefault("")) ?: return null
        if (s.total != total || s.tag != tag || (tag == null && s.linkHash != Origin.linkId(url))) return null
        return Parts(url, tag, total, s.segments.map { Seg(it.first, it.second, it.third) })
    }

    /** Smoothed bytes-per-second from (bytes done, time) samples: an exponential average, so the number a user
     *  reads does not jump with every buffer. Sampling with no progress decays it towards 0. */
    private class SpeedMeter {
        private var lastAt = 0L; private var lastBytes = 0L; private var ema = 0.0
        @Synchronized fun sample(bytes: Long, now: Long = System.currentTimeMillis()): Long {
            if (lastAt == 0L || bytes < lastBytes) { lastAt = now; lastBytes = bytes; ema = 0.0; return 0 }
            val dt = now - lastAt
            if (dt < 250) return ema.toLong()
            val inst = (bytes - lastBytes) * 1000.0 / dt
            lastAt = now; lastBytes = bytes
            ema = if (ema == 0.0) inst else ema * 0.7 + inst * 0.3
            return ema.toLong()
        }
        @Synchronized fun reset() { lastAt = 0; lastBytes = 0; ema = 0.0 }
    }
    private val meters = ConcurrentHashMap<String, SpeedMeter>()
    private fun meter(name: String) = meters.getOrPut(name) { SpeedMeter() }

    /** Which file a half-finished `.tmp` belongs to. On disk, because the `.tmp` outlives a restart of Orion too. */
    private class Origin(val tag: String, val total: Long, val link: String) {
        /** Without a tag to tell, the link has to be the same one, as in [Parts.fits]. */
        fun fits(url: String) = tag.isNotEmpty() || link == linkId(url)
        /** Whether [r] continues this file from byte [at]. A server that leaves something out is not held against it. */
        fun continues(r: Response, at: Long): Boolean {
            val now = tagOf(r); val size = totalOf(r); val from = r.header("Content-Range")?.substringAfter("bytes ")?.substringBefore('-')?.trim()?.toLongOrNull()
            return (now == null || tag.isEmpty() || now == tag) && (size == null || total <= 0 || size == total) && (from == null || from == at)
        }
        fun save(f: File) = f.writeText("$tag\n$total\n$link")
        companion object {
            fun read(f: File): Origin? = runCatching { f.readLines().let { Origin(it[0], it[1].toLong(), it[2]) } }.getOrNull()
            /** Hashed: a signed link can carry a secret, and the downloads folder is not private on older phones. */
            fun linkId(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
    private fun originFile(name: String) = File(dir(), "$name.tmp.origin")
    private fun dropTemp(name: String) { File(dir(), "$name.tmp").delete(); originFile(name).delete() }
    private fun tagOf(r: Response) = r.header("ETag") ?: r.header("Last-Modified")
    private fun totalOf(r: Response) = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
    private fun dropParts(name: String) { parts.remove(name); partsFile(name).delete(); partsStateFile(name).delete(); File(dir(), "$name.parts.state.tmp").delete() }

    /** For entry points that start without the store (the APK installer sheet): the folder only, no cleanup of other downloads. */
    fun attach(ctx: Context) { if (!::app.isInitialized) app = ctx.applicationContext }

    fun init(ctx: Context, keep: String?) {
        app = ctx.applicationContext
        // Start Prism's core in the background when its .so is shipped; a no-op
        // (availability = Unavailable) until then. Never blocks init.
        runCatching { mj.store.prism.PrismBridge.warmUp(app, dir()) }
        runCatching {
            File(dir(), ".nomedia").createNewFile()
            dir().listFiles { f -> f.name.startsWith("MJStore_") && f.name.endsWith(".apk") && f.name != keep && !jobs.containsKey(f.name) }?.forEach { it.delete() }
            // A split download resumes after a restart from its .parts data + .parts.state pair. Either file
            // without a valid partner is an orphan (left by a crash, a cancel, or an older Orion) and goes.
            dir().listFiles()?.let { files ->
                files.filter { it.name.endsWith(".parts.state.tmp") && !jobs.containsKey(it.name.removeSuffix(".parts.state.tmp")) }.forEach { it.delete() }
                files.filter { it.name.endsWith(".parts") }.forEach { f ->
                    val base = f.name.removeSuffix(".parts")
                    val keep = jobs.containsKey(base) || parts.containsKey(base) ||
                        decodePartsState(runCatching { partsStateFile(base).readText() }.getOrDefault(""))?.total == f.length()
                    if (!keep) { f.delete(); partsStateFile(base).delete() }
                }
                files.filter { it.name.endsWith(".parts.state") }.forEach { f ->
                    val base = f.name.removeSuffix(".parts.state")
                    if (!partsFile(base).exists() && !jobs.containsKey(base)) f.delete()
                }
            }
        }
    }

    fun dir(): File = (app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(app.filesDir, "downloads")).apply { mkdirs() }
    fun io(block: () -> Unit) { scope.launch { runCatching(block) } }

    fun file(name: String?): File? {
        if (name.isNullOrBlank() || name == "." || name == ".." || '/' in name || '\\' in name) return null
        val d = dir().canonicalFile; val f = File(d, name).canonicalFile
        return f.takeIf { it.parentFile == d }
    }

    fun active(): List<String> = ArrayList(jobs.keys)

    /** [urgent] skips the queue: a required Orion update must not wait for other downloads. */
    @OptIn(DelicateCoroutinesApi::class)
    fun start(url: String, fileName: String, urgent: Boolean = false): String {
        if (file(fileName) == null) throw NativeError("INVALID_FILE_NAME")
        if (jobs.containsKey(fileName)) return fileName
        cancelled -= fileName
        val turn = if (urgent) null else gate.join()
        // Queued and (for a resumed split download) already-downloaded bytes are true from the first emission,
        // so the queue never shows a waiting download as running or a resumed one as starting from zero.
        val known = parts[fileName]
        meter(fileName).reset()
        state.update { it + (fileName to Dl(fileName,
            progress = known?.let { DownloadProgress.percent(it.done(), it.total) } ?: 0,
            queued = turn != null && !turn.isCompleted,
            downloadedBytes = known?.done() ?: 0L, totalBytes = known?.total ?: 0L,
            segments = known?.segmentCount() ?: 0)) }
        if (wake == null) wake = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Orion:DownloadLock").apply { setReferenceCounted(false) }
        stayAwake()
        // Atomic: a download cancelled before its first step still runs its cleanup and gives its place back
        jobs[fileName] = scope.launch(start = CoroutineStart.ATOMIC) { run(url, fileName, turn) }
        DownloadService.sync(app)
        return fileName
    }

    private fun stayAwake() { wake?.acquire(30 * 60 * 1000L) }

    fun cancel(fileName: String) {
        if (!jobs.containsKey(fileName)) throw NativeError("INVALID_DOWNLOAD_ID")
        cancelled += fileName
        // If Prism owns this download, pause+delete it there too (no-op otherwise).
        runCatching { mj.store.prism.PrismBridge.cancel(fileName) }
        calls.keys.filter { it == fileName || it.startsWith("$fileName#") }.forEach { calls.remove(it)?.cancel() }; jobs[fileName]?.cancel()
    }

    /** getDownloadProgress semantics: active → RUNNING/FAILED, else SUCCESSFUL only when the file exists and is non-empty. */
    fun status(fileName: String): Dl = state.value[fileName]?.takeIf { it.status != DlStatus.SUCCESSFUL }
        ?: file(fileName)?.takeIf { it.exists() && it.length() > 0 }?.let { Dl(fileName, 100, DlStatus.SUCCESSFUL, downloadedBytes = it.length(), totalBytes = it.length()) } ?: Dl(fileName, 0, DlStatus.FAILED)

    fun forget(fileName: String) = state.update { it - fileName }

    private fun set(name: String, fn: (Dl) -> Dl) = state.update { m -> m[name]?.let { m + (name to fn(it)) } ?: m }

    private suspend fun run(url: String, name: String, turn: Deferred<Unit>?) {
        var result = R.RETRY
        try {
            // Urgent (self-update) downloads never wait for, or depend on, Prism.
            if (turn == null) result = fetch(url, name, urgent = true)
            else gate.withSlot(turn, onWait = { set(name) { it.copy(queued = true, speedBytesPerSec = 0) } }) {
                set(name) { it.copy(queued = false) }
                // The time spent waiting does not count against the 30 minutes
                stayAwake()
                result = fetch(url, name, urgent = false)
            }
        } finally {
            calls.keys.filter { it == name || it.startsWith("$name#") }.forEach { calls.remove(it) }
            // Only a finished (or cancelled) download gives up its parts: a failed one keeps them so the next try fetches only the rest.
            if (result == R.OK || name in cancelled) dropParts(name)
            meters.remove(name)
            if (name in cancelled) { dropTemp(name); forget(name) }
            else set(name) { if (result == R.OK) it.copy(progress = 100, status = DlStatus.SUCCESSFUL, speedBytesPerSec = 0,
                downloadedBytes = if (it.totalBytes > 0) it.totalBytes else it.downloadedBytes)
                else it.copy(status = DlStatus.FAILED, speedBytesPerSec = 0) }
            // Publish final status and part cleanup before dropping from active() so observers never see a stale RUNNING state.
            jobs.remove(name)
            if (jobs.isEmpty()) wake?.takeIf { it.isHeld }?.release()
        }
    }

    private suspend fun fetch(url: String, name: String, urgent: Boolean): R {
        if (!urgent && name !in cancelled && prismFirst(url, name)) return R.OK
        var result = R.RETRY; var tries = 0
        while (tries < 3 && name !in cancelled) {
            result = runCatching { attempt(url, name) }.getOrDefault(R.RETRY)
            if (result != R.RETRY || name in cancelled) break
            tries++; delay(tries * 2000L)
        }
        return result
    }

    /**
     * One attempt through Prism's Rust core. True only when the finished file is
     * at `dir()/name`; every other outcome (core absent, ineligible URL, Prism
     * failure or stall, cancel) returns false and the Kotlin engine below runs
     * exactly as before. The queue gate, wake lock and foreground service are
     * already held by the caller, so Prism downloads obey `maxDownloads` too.
     */
    private suspend fun prismFirst(url: String, name: String): Boolean {
        val bridge = mj.store.prism.PrismBridge
        // Token downloads stay here: Prism's WebSession cannot send Authorization.
        if (bridge.ineligibleReason(url, AssetAuth.headers(url).isNotEmpty()) != null) return false
        if (!bridge.awaitReady(app, dir(), PRISM_READY_TIMEOUT_MS)) return false
        if (name in cancelled) return false
        // MJ's `#<page>` fragment is the Referer, never part of the request.
        val referer = url.substringAfter('#', "").takeIf { it.startsWith("http") }
        val cleanUrl = url.substringBefore('#')
        val outcome = runCatching {
            bridge.download(cleanUrl, name, dir(), referer) { downloaded, total, speed, segments ->
                set(name) {
                    it.copy(
                        progress = if (total > 0) DownloadProgress.percent(downloaded, total) else it.progress,
                        downloadedBytes = if (total > 0) downloaded.coerceIn(0L, total) else downloaded.coerceAtLeast(0L),
                        totalBytes = if (total > 0) total else it.totalBytes,
                        speedBytesPerSec = speed,
                        segments = segments,
                    )
                }
            }
        }.getOrNull() ?: return false
        return when (outcome) {
            is mj.store.prism.PrismBridge.Outcome.Completed ->
                outcome.file.name == name && outcome.file.isFile && outcome.file.length() > 0
            is mj.store.prism.PrismBridge.Outcome.Fallback -> false
        }
    }

    /** How long a queued download waits for the Prism core before using the Kotlin engine. */
    private const val PRISM_READY_TIMEOUT_MS = 5_000L

    /** A link may end in `#<page address>`: that page is sent as the Referer (the fragment itself is never part of the request). */
    private fun req(url: String) = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android 13) Chrome/110.0.0.0").header("Accept-Encoding", "identity").also { b ->
        url.substringAfter('#', "").takeIf { it.startsWith("http") }?.let { b.header("Referer", it) }
    }

    /** Probes a download URL for its byte size via HEAD, falling back to a 1-byte Range request. */
    suspend fun probeSize(url: String): Long? = withContext(Dispatchers.IO) {
        if (!url.startsWith("http", ignoreCase = true)) return@withContext null
        runCatching {
            client.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
                .newCall(req(url).head().build()).execute().use { r ->
                    if (r.code in 200..299) {
                        r.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }?.let { return@withContext it }
                    }
                }
        }
        runCatching {
            client.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
                .newCall(req(url).header("Range", "bytes=0-0").build()).execute().use { r ->
                    if (r.code == 206) {
                        r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()?.takeIf { it > 0L }?.let { return@withContext it }
                    }
                    if (r.code == 200) {
                        r.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }?.let { return@withContext it }
                    }
                }
        }
        null
    }

    /** Null when the file is small or the server can't split it: the caller falls back to one stream. */
    private suspend fun split(url: String, name: String, fin: File): R? {
        val ref = url.substringAfter('#', "")
        var tag: String? = null
        val (real, total) = h1.newBuilder().readTimeout(12, TimeUnit.SECONDS).build().newCall(req(url).header("Range", "bytes=0-0").build()).also { calls[name] = it }.execute().use { r ->
            if (r.code != 206 || r.body.contentType()?.toString()?.contains("text/html") == true) return null
            tag = tagOf(r)
            r.request.url.toString() to (totalOf(r) ?: return null)
        }
        if (total < MIN_SPLIT) return null
        // Its own name, so a single-stream resume never mistakes a half-filled split file for a finished prefix.
        // Resume order: this process's segments, then persisted state from an earlier run, then a fresh layout -
        // each only when it still describes the file the server has now.
        val temp = partsFile(name)
        val file = parts[name]?.takeIf { it.fits(url, tag, total) && temp.length() == total }
            ?: loadParts(name, url, tag, total)?.also { parts[name] = it }
            ?: run {
                dropParts(name)
                RandomAccessFile(temp, "rw").use { it.setLength(total) }
                Parts.fresh(url, tag, total).also { parts[name] = it; saveParts(name, it) }
            }
        file.beginSession()
        val before = file.done(); val stalled = AtomicBoolean(); val changed = AtomicBoolean()
        set(name) { it.copy(progress = DownloadProgress.percent(before, total), downloadedBytes = before, totalBytes = total, speedBytesPerSec = 0, segments = file.segmentCount()) }
        coroutineScope {
            // Some servers (often what TVs reach through) accept the ranges and then send nothing: after 15 s without a byte, give up on the open connections
            val ticker = launch {
                var seen = -1L; var still = 0; var tick = 0
                while (true) {
                    delay(500); val now = file.done()
                    set(name) { it.copy(progress = DownloadProgress.percent(now, total), downloadedBytes = now, totalBytes = total,
                        speedBytesPerSec = meter(name).sample(now), segments = file.segmentCount()) }
                    // Persist about every 2 s, so a kill loses at most the last couple of seconds of progress.
                    if (++tick % 4 == 0 && file.dirty) saveParts(name, file)
                    if (now == seen) { if (++still >= 30) { still = 0; stalled.set(true); calls.keys.filter { it.startsWith("$name#") }.forEach { calls.remove(it)?.cancel() } } } else { seen = now; still = 0 }
                }
            }
            // One worker per segment the file size earns. A worker that finishes early steals the tail of the
            // largest running segment instead of idling, so the worker count stays useful to the last byte.
            (0 until segmentsFor(total)).map {
                async(Dispatchers.IO) { segmentWorker(name, file, temp, real, ref, tag, total, stalled, changed) }
            }.awaitAll()
            ticker.cancel()
        }
        if (name in cancelled) return R.RETRY
        // Replaced on the server while the segments came down: they no longer belong together, and one plain stream takes over
        if (changed.get()) { dropParts(name); return null }
        saveParts(name, file)
        // Segments broke off, but some data came: keep it, the next try asks only for the rest. If nothing came at all, splitting
        // does not work here and one plain stream takes over.
        if (file.done() != total || temp.length() != total) return if (file.done() > before) R.RETRY else null
        fin.delete(); return if (temp.renameTo(fin)) R.OK else R.RETRY
    }

    /** Claims segments until none are left worth taking. A segment that exhausts its retries is left for the next
     *  round; the worker moves on to other queued segments instead of idling. */
    private suspend fun segmentWorker(name: String, file: Parts, temp: File, real: String, ref: String, tag: String?, total: Long, stalled: AtomicBoolean, changed: AtomicBoolean) {
        while (name !in cancelled && !stalled.get() && !changed.get()) {
            val seg = file.claim() ?: return
            var ok = false
            for (t in 0 until 3) {
                ok = runCatching { fetchSegment(name, file, seg, temp, real, ref, tag, total, stalled, changed) }.getOrDefault(false)
                if (ok || name in cancelled || stalled.get() || changed.get()) break
                if (t < 2) delay((t + 1) * 1000L)
            }
            file.finish(seg)
        }
    }

    /** One attempt at one segment, from where it left off to its current end (which a thief may shrink mid-read). */
    private fun fetchSegment(name: String, file: Parts, seg: Seg, temp: File, real: String, ref: String, tag: String?, total: Long, stalled: AtomicBoolean, changed: AtomicBoolean): Boolean {
        var pos = seg.next()
        if (pos > seg.end) return true
        h1.newCall(req(if (ref.isEmpty()) real else "$real#$ref").header("Range", "bytes=$pos-${seg.end}").build())
            .also { calls["$name#${seg.start}"] = it }.execute().use { r ->
            if (r.code != 206) return false
            val now = tagOf(r); val size = totalOf(r)
            val from = r.header("Content-Range")?.substringAfter("bytes ")?.substringBefore('-')?.trim()?.toLongOrNull()
            if (tag != null && now != null && now != tag || size != null && size != total) { changed.set(true); return false }
            if (from != null && from != pos) return false
            RandomAccessFile(temp, "rw").use { out ->
                val buf = ByteArray(1 shl 16); val inp = r.body.byteStream()
                while (true) {
                    if (name in cancelled || stalled.get() || changed.get()) return false
                    val curEnd = seg.end
                    if (pos > curEnd) break
                    val n = inp.read(buf, 0, minOf(buf.size.toLong(), curEnd - pos + 1).toInt()); if (n < 0) break
                    var stolen = false
                    // Write and account under the segment lock: a steal either happens before this buffer (the part
                    // past the new end is discarded, the thief re-fetches it) or after it (the split point is past
                    // these bytes). Either way no byte is written or counted twice.
                    synchronized(file.lock) {
                        val allowed = (seg.end - pos + 1).coerceIn(0L, n.toLong()).toInt()
                        if (allowed > 0) { out.seek(pos); out.write(buf, 0, allowed); seg.got.addAndGet(allowed.toLong()); file.dirty = true; pos += allowed }
                        stolen = allowed < n
                    }
                    if (stolen) break
                }
                out.fd.sync()
            }
        }
        return seg.complete()
    }
    private suspend fun attempt(url: String, name: String): R {
        val temp = File(dir(), "$name.tmp"); val fin = File(dir(), name)
        // Only a file that is known to be the same one is continued
        val origin = Origin.read(originFile(name))?.takeIf { it.fits(url) }
        if (origin == null) dropTemp(name)
        var existing = if (temp.exists()) temp.length() else 0L
        // A probe that times out or breaks falls through to the plain stream instead of retrying the split forever.
        // GitHub archive ZIPs do not support byte ranges and regenerate on each request, so skip the split probe.
        if (existing == 0L && "/archive/" !in url.lowercase()) for (round in 1..MAX_SEGMENTS) {
            val beforeRound = parts[name]?.done() ?: 0L
            val r = runCatching { split(url, name, fin) }.getOrElse { if (parts.containsKey(name)) R.RETRY else null } ?: break
            // Another round only while rounds keep making progress: a server that allows a single connection
            // finishes a segment or two each time, but a dead one must reach fetch()'s backoff, not spin here.
            if (r != R.RETRY || name in cancelled || round == MAX_SEGMENTS || (parts[name]?.done() ?: 0L) <= beforeRound) return r
            delay(1000)
        }
        val rb = req(url)
        if (existing > 0) {
            rb.header("Range", "bytes=$existing-")
            // The server then sends the whole file when it changed. Weak tags are not allowed here; the answer is checked below as well.
            origin?.tag?.takeIf { it.isNotEmpty() && !it.startsWith("W/") }?.let { rb.header("If-Range", it) }
        }
        val call = client.newCall(rb.build()).also { calls[name] = it }
        call.execute().use { r ->
            if (existing > 0 && r.code == 416) { dropTemp(name); return R.RETRY }
            if (r.code == 408 || r.code == 429 || r.code >= 500) return R.RETRY
            if (r.code >= 400 || r.body.contentType()?.toString()?.contains("text/html") == true) return R.FATAL
            if (existing > 0 && r.code == 206 && origin?.continues(r, existing) != true) { dropTemp(name); return R.RETRY }
            // The server does send the file this way, so the parts are no longer needed
            dropParts(name)
            var total = r.body.contentLength(); val resume = r.code == 206
            if (resume) total += existing else existing = 0
            set(name) { it.copy(segments = 1, speedBytesPerSec = 0, downloadedBytes = existing, totalBytes = if (total > 0) total else 0L,
                progress = if (total > 0) DownloadProgress.percent(existing, total) else it.progress) }
            RandomAccessFile(temp, "rw").use { out ->
                if (resume) out.seek(existing) else { out.setLength(0); Origin(tagOf(r).orEmpty(), total, Origin.linkId(url)).save(originFile(name)) }
                val buf = ByteArray(1 shl 16); var dl = existing; var last = 0L
                r.body.byteStream().use { inp ->
                    while (true) {
                        if (name in cancelled || !scope.isActive) return R.RETRY
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); dl += n
                        val now = System.currentTimeMillis()
                        if (now - last > 500) { last = now; val speed = meter(name).sample(dl, now); set(name) { it.copy(progress = if (total > 0) DownloadProgress.percent(dl, total) else it.progress, downloadedBytes = if (total > 0) dl.coerceAtMost(total) else dl, totalBytes = if (total > 0) total else 0L, speedBytesPerSec = speed, segments = 1) } }
                    }
                }
                out.fd.sync()
            }
            if (total > 0 && temp.length() < total) return R.RETRY
            fin.delete(); return if (temp.renameTo(fin)) { originFile(name).delete(); R.OK } else R.RETRY
        }
    }
}

/** Tokens that may ride along with a download, and only to the host or scoped repository they belong to. A redirect to another host loses them. */
object AssetAuth {
    @Volatile var github = ""
    @Volatile var gitlab = ""
    @Volatile var codeberg = ""
    @Volatile var repoTokens: Map<String, String> = emptyMap()
    @Volatile var gitlabHosts: Set<String> = setOf("gitlab.com")

    fun headers(url: String, host: String = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")): Map<String, String> {
        val h = host.lowercase().removePrefix("www.")
        val tokens = HostTokens(github, gitlab, codeberg, repoTokens)
        val scoped = Orbit.resolveTokenForUrl(url, tokens)
        return when {
            h == "api.github.com" && scoped.isNotEmpty() -> mapOf("Authorization" to "Bearer $scoped", "Accept" to "application/octet-stream")
            h == "codeberg.org" && scoped.isNotEmpty() -> mapOf("Authorization" to "token $scoped")
            scoped.isNotEmpty() && (h == "gitlab.com" || h in gitlabHosts) -> mapOf("PRIVATE-TOKEN" to scoped)
            else -> emptyMap()
        }
    }

    fun arm(s: Settings, orbit: List<OrbitApp>) {
        github = s.githubToken.trim(); gitlab = s.gitlabToken.trim(); codeberg = s.codebergToken.trim()
        val combined = LinkedHashMap<String, String>()
        s.repoTokens.forEach { (k, v) ->
            val nk = Orbit.normalizeTokenScope(k)
            if (nk.isNotEmpty() && v.isNotBlank()) combined[nk] = v.trim()
        }
        orbit.forEach { o ->
            if (o.token.isNotBlank()) {
                val nk = Orbit.normalizeTokenScope(o.url)
                if (nk.isNotEmpty()) combined[nk] = o.token.trim()
            }
        }
        repoTokens = combined
        gitlabHosts = orbit.mapNotNull { o ->
            if (Orbit.sourceOf(o.url) != OrbitSource.GITLAB) null else runCatching { java.net.URI(o.url).host?.lowercase() }.getOrNull()
        }.toSet() + "gitlab.com"
    }
}

private class AssetAuthGuard : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val req = chain.request()
        val extra = AssetAuth.headers(req.url.toString(), req.url.host)
        val b = req.newBuilder()
        if (extra.isEmpty()) b.removeHeader("Authorization").removeHeader("PRIVATE-TOKEN")
        else extra.forEach { (k, v) -> b.header(k, v) }
        return chain.proceed(b.build())
    }
}

/** Foreground keep-alive for active downloads (channel orion_downloads_foreground, id 7301). */
class DownloadService : Service() {
    private val scope = MainScope()
    private var watch: Job? = null
    /** Running downloads and average progress, as last shown. */
    private var shown = 0 to 0

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching { ServiceCompat.startForeground(this, ID, note(shown.first, shown.second), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }.onFailure { stopSelf(); return START_NOT_STICKY }
        if (watch == null) watch = scope.launch {
            Downloads.state.collect { m ->
                val active = m.values.filter { it.status == DlStatus.RUNNING }
                if (active.isEmpty()) { ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
                else {
                    val running = active.filter { !it.queued }
                    val sized = running.filter { it.totalBytes > 0 || it.progress > 0 }
                    val avg = if (sized.isEmpty()) 0 else sized.sumOf { DownloadProgress.clampPercent(it.progress) } / sized.size
                    // Several downloads report twice a second each. Only a notification that reads differently is posted.
                    val now = running.size to avg
                    if (now != shown) {
                        shown = now
                        runCatching { NotificationManagerCompat.from(this@DownloadService).notify(ID, note(now.first, avg)) }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun note(count: Int, avg: Int): Notification {
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (count > 1) getString(R.string.dl_downloads_in_progress, count) else getString(R.string.dl_downloading))
            .setContentText(if (avg in 1..99) getString(R.string.dl_progress_background, avg) else getString(R.string.dl_will_keep_going_background))
            .setOnlyAlertOnce(true).setOngoing(true).setSilent(true).setCategory(NotificationCompat.CATEGORY_PROGRESS).setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, DownloadProgress.clampPercent(avg), avg <= 0)
            .apply { launch?.let { setContentIntent(PendingIntent.getActivity(this@DownloadService, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)) } }
            .build()
    }

    companion object {
        const val CHANNEL = "orion_downloads_foreground"
        const val ID = 7301
        fun ensureChannel(ctx: Context) = NotificationManagerCompat.from(ctx).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName(ctx.getString(R.string.dl_download_progress)).setShowBadge(false).build())
        fun sync(ctx: Context) { runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) } }
    }
}
