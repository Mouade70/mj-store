package mj.store.prism

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * PrismBridge download orchestration against a fake reflective core backed by
 * a real local HTTP server. The real `libprism_mobile.so` is Android-only and
 * cannot load on the JVM, so this tests everything MJ Store owns — progress,
 * completion/move, cancel, stall/failure fallback with partial cleanup,
 * Range resume after a dropped connection — and fakes only the core's side
 * of the UniFFI surface (same method names/arities the bridge reflects on).
 * The .so itself still needs the phone test in docs/PRISM_BRIDGE.md.
 */
class PrismDownloadTest {

    enum class FakeKind { HTTP, VIDEO }
    enum class FakeStatus { DOWNLOADING, COMPLETED, FAILED }

    class FakeCapture(val id: String, val kind: FakeKind)
    class FakeItem(val id: String, @Volatile var status: FakeStatus, @Volatile var path: String?)
    class FakeProgress(val id: String, val downloaded: Long, val size: Long, val speed: Long, val connections: Int)
    class FakeDetails(val item: FakeItem, val progress: FakeProgress)

    enum class Mode { NORMAL, FAIL, STALL, SLOW, VIDEO, MISSING_FILE, THROW, RENAME }

    /** Minimal stand-in for the UniFFI `Prism` object. */
    inner class FakeCore(val mode: Mode) {
        @Volatile var item: FakeItem? = null
        @Volatile var downloaded: Long = 0
        @Volatile var total: Long = 0
        val paused = AtomicBoolean(false)
        val deletedWithFiles = AtomicBoolean(false)
        val captureCancelled = AtomicBoolean(false)
        @Volatile private var url: String = ""
        @Volatile private var target: File? = null

        fun captureOpen(url: String, session: Any?): FakeCapture {
            if (mode == Mode.THROW) error("core exploded")
            this.url = url
            return FakeCapture("cap-1", if (mode == Mode.VIDEO) FakeKind.VIDEO else FakeKind.HTTP)
        }

        fun captureCancel(id: String) { captureCancelled.set(true) }

        suspend fun captureConfirm(answer: Any): FakeItem {
            val fileName = answer.javaClass.getMethod("getFileName").invoke(answer) as String
            val saveDir = answer.javaClass.getMethod("getSaveDir").invoke(answer) as String
            val file = File(saveDir, if (mode == Mode.RENAME) "$fileName.prism" else fileName)
            target = file
            val created = FakeItem("item-1", FakeStatus.DOWNLOADING, file.absolutePath)
            item = created
            Thread({ runDownload(file, created) }, "fake-prism").apply { isDaemon = true }.start()
            return created
        }

        private fun runDownload(file: File, created: FakeItem) {
            try {
                when (mode) {
                    Mode.FAIL -> {
                        file.writeBytes(ByteArray(1000) { 7 })
                        downloaded = 1000; total = 5000
                        created.status = FakeStatus.FAILED
                    }
                    Mode.STALL -> {
                        file.writeBytes(ByteArray(10) { 1 })
                        downloaded = 10; total = 5000
                        // Never progresses again: the bridge watchdog must fire.
                    }
                    Mode.MISSING_FILE -> {
                        downloaded = 5000; total = 5000
                        created.status = FakeStatus.COMPLETED // but no file written
                    }
                    else -> {
                        // Real HTTP download with Range resume: if the server
                        // drops mid-body, reconnect from the byte we have —
                        // the behaviour Prism's core provides on device.
                        var attempts = 0
                        while (true) {
                            attempts++
                            val have = if (file.exists()) file.length() else 0L
                            val conn = URI(url).toURL().openConnection() as HttpURLConnection
                            if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
                            val code = conn.responseCode
                            check(code == 200 || code == 206) { "HTTP $code" }
                            val rangeTotal = conn.getHeaderField("Content-Range")
                                ?.substringAfter('/')?.toLongOrNull()
                            total = rangeTotal ?: conn.contentLengthLong
                            try {
                                conn.inputStream.use { input ->
                                    java.io.FileOutputStream(file, have > 0).use { out ->
                                        val buf = ByteArray(8192)
                                        while (true) {
                                            if (paused.get()) return
                                            val n = input.read(buf)
                                            if (n < 0) break
                                            out.write(buf, 0, n)
                                            downloaded = file.length()
                                            if (mode == Mode.SLOW) Thread.sleep(30)
                                        }
                                    }
                                }
                            } catch (e: java.io.IOException) {
                                // Premature EOF on a dropped connection: fall
                                // through to the Range resume below.
                                if (attempts >= 5) throw e
                            }
                            downloaded = file.length()
                            if (downloaded >= total || attempts >= 5) break
                            // Short read (dropped connection): resume with Range.
                        }
                        created.status =
                            if (file.length() >= total && total > 0) FakeStatus.COMPLETED
                            else FakeStatus.FAILED
                    }
                }
            } catch (e: Exception) {
                created.status = FakeStatus.FAILED
            }
        }

        fun details(id: String): FakeDetails =
            FakeDetails(item!!, FakeProgress(id, downloaded, total, 12345, 4))

        fun pauseItems(ids: List<String>) { paused.set(true) }

        suspend fun deleteItems(ids: List<String>, deleteFiles: Boolean, permanent: Boolean): Boolean {
            if (deleteFiles) {
                deletedWithFiles.set(true)
                target?.delete()
            }
            return true
        }
    }

    /** Local HTTP server with Range support and an optional first-drop. */
    inner class Server(val body: ByteArray, val dropFirstAt: Int = -1) {
        private val socket = ServerSocket(0, 50)
        private val pool = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        val rangeStarts = CopyOnWriteArrayList<Long>()
        @Volatile private var dropped = false
        val url = "http://127.0.0.1:${socket.localPort}/app.apk"

        init {
            pool.execute {
                while (true) {
                    val c = runCatching { socket.accept() }.getOrNull() ?: break
                    pool.execute { runCatching { c.use(::answer) } }
                }
            }
        }

        fun close() = socket.close()

        private fun answer(c: Socket) {
            val lines = c.getInputStream().bufferedReader()
                .let { r -> generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.toList() }
            if (lines.isEmpty()) return
            val range = lines.firstOrNull { it.startsWith("Range:", true) }
                ?.substringAfter("bytes=")?.trim()
            val from = range?.substringBefore('-')?.toLongOrNull() ?: 0L
            if (range != null) rangeStarts += from
            val out = c.getOutputStream()
            val head = if (range == null) "200 OK"
            else "206 Partial Content\r\nContent-Range: bytes $from-${body.size - 1}/${body.size}"
            out.write(
                ("HTTP/1.1 $head\r\nContent-Type: application/octet-stream\r\n" +
                    "Content-Length: ${body.size - from}\r\nConnection: close\r\n\r\n").toByteArray(),
            )
            val send = if (dropFirstAt > 0 && !dropped && range == null) {
                dropped = true
                dropFirstAt
            } else body.size - from.toInt()
            out.write(body, from.toInt(), send)
            out.flush()
        }
    }

    private lateinit var dir: File
    private val servers = mutableListOf<Server>()
    private val content = Random(42).nextBytes(300_001)

    @Before fun setUp() {
        dir = Files.createTempDirectory("prism-test").toFile()
        PrismBridge.pollMs = 50
        PrismBridge.stallMs = 30_000
    }

    @After fun tearDown() {
        PrismBridge.coreForTest = null
        PrismBridge.pollMs = 2_000
        PrismBridge.stallMs = 180_000
        servers.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun server(dropFirstAt: Int = -1): Server =
        Server(content, dropFirstAt).also { servers += it }

    private fun download(core: FakeCore, url: String, name: String = "app.apk"): PrismBridge.Outcome {
        PrismBridge.coreForTest = core
        val progress = CopyOnWriteArrayList<Long>()
        val outcome = runBlocking {
            withTimeout(30_000) {
                PrismBridge.download(url, name, dir, null) { done, _, _, _ -> progress += done }
            }
        }
        lastProgress = progress
        return outcome
    }
    private var lastProgress: List<Long> = emptyList()

    @Test fun downloadCompletesWithExactBytesAndProgress() {
        val s = server()
        val outcome = download(FakeCore(Mode.NORMAL), s.url)
        assertTrue(outcome is PrismBridge.Outcome.Completed)
        assertArrayEquals(content, File(dir, "app.apk").readBytes())
        assertTrue("progress reported", lastProgress.isNotEmpty())
        assertEquals(content.size.toLong(), lastProgress.max())
    }

    @Test fun droppedConnectionResumesWithRange() {
        val dropAt = 120_000
        val s = server(dropFirstAt = dropAt)
        val outcome = download(FakeCore(Mode.NORMAL), s.url)
        assertTrue(outcome is PrismBridge.Outcome.Completed)
        assertArrayEquals(content, File(dir, "app.apk").readBytes())
        assertEquals(listOf(dropAt.toLong()), s.rangeStarts.toList())
    }

    @Test fun renamedCoreFileIsMovedToExactTarget() {
        val s = server()
        val outcome = download(FakeCore(Mode.RENAME), s.url)
        assertTrue(outcome is PrismBridge.Outcome.Completed)
        assertArrayEquals(content, File(dir, "app.apk").readBytes())
        assertFalse(File(dir, "app.apk.prism").exists())
    }

    @Test fun failureFallsBackAndDeletesPartial() {
        val s = server()
        val core = FakeCore(Mode.FAIL)
        val outcome = download(core, s.url)
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
        // Partial must be gone before the Kotlin engine writes the same name.
        assertFalse(File(dir, "app.apk").exists())
        assertTrue(core.deletedWithFiles.get())
    }

    @Test fun stallFallsBackAndDeletesPartial() {
        PrismBridge.stallMs = 400
        val s = server()
        val core = FakeCore(Mode.STALL)
        val outcome = download(core, s.url)
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
        assertTrue((outcome as PrismBridge.Outcome.Fallback).reason.contains("stalled"))
        assertFalse(File(dir, "app.apk").exists())
        assertTrue(core.deletedWithFiles.get())
    }

    @Test fun completedButMissingFileFallsBack() {
        val s = server()
        val outcome = download(FakeCore(Mode.MISSING_FILE), s.url)
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
    }

    @Test fun nonHttpCaptureFallsBackAndCancelsCapture() {
        val s = server()
        val core = FakeCore(Mode.VIDEO)
        val outcome = download(core, s.url)
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
        assertTrue(core.captureCancelled.get())
    }

    @Test fun coreExceptionFallsBack() {
        val s = server()
        val outcome = download(FakeCore(Mode.THROW), s.url)
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
    }

    @Test fun cancelPausesDeletesAndDoesNotComplete() {
        val s = server()
        val core = FakeCore(Mode.SLOW)
        PrismBridge.coreForTest = core
        val outcome = runBlocking {
            val job = async {
                PrismBridge.download(s.url, "app.apk", dir, null) { _, _, _, _ -> }
            }
            // Wait until bytes are flowing, then cancel like Downloads.cancel does.
            val deadline = System.currentTimeMillis() + 10_000
            while (core.downloaded == 0L && System.currentTimeMillis() < deadline) delay(20)
            assertTrue(core.downloaded > 0)
            PrismBridge.cancel("app.apk")
            withTimeout(15_000) { job.await() }
        }
        assertTrue(outcome is PrismBridge.Outcome.Fallback)
        assertEquals("cancelled", (outcome as PrismBridge.Outcome.Fallback).reason)
        // Pause+delete run async on the bridge scope; give them a moment.
        val deadline = System.currentTimeMillis() + 10_000
        while (!core.deletedWithFiles.get() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertTrue(core.paused.get())
        assertTrue(core.deletedWithFiles.get())
        assertFalse(File(dir, "app.apk").exists())
    }

    @Test fun duplicateFileNameIsRefusedWhileDownloading() {
        val s = server()
        val core = FakeCore(Mode.SLOW)
        PrismBridge.coreForTest = core
        runBlocking {
            val first = async {
                PrismBridge.download(s.url, "app.apk", dir, null) { _, _, _, _ -> }
            }
            val deadline = System.currentTimeMillis() + 10_000
            while (core.downloaded == 0L && System.currentTimeMillis() < deadline) delay(20)
            val second = withTimeout(10_000) {
                PrismBridge.download(s.url, "app.apk", dir, null) { _, _, _, _ -> }
            }
            assertTrue(second is PrismBridge.Outcome.Fallback)
            PrismBridge.cancel("app.apk")
            withTimeout(15_000) { first.await() }
        }
    }
}
