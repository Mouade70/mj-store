package mj.store.prism

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orion.store.platform.DlStatus
import com.orion.store.platform.Downloads
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.net.ServerSocket
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Fallback contract at the [Downloads] level: with the Prism core absent
 * (this JVM has no Android .so — exactly the fresh-clone / broken-core case)
 * or disabled, downloads still complete on the Kotlin engine, byte-exact,
 * from a local server. Prism must never be a single point of failure.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PrismFallbackTest {
    private val content = Random(7).nextBytes(200_003)
    private val socket = ServerSocket(0, 50)
    private val pool = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
    private val url = "http://127.0.0.1:${socket.localPort}/app.apk"

    init {
        pool.execute {
            while (true) {
                val c = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute {
                    runCatching {
                        c.use { conn ->
                            val lines = conn.getInputStream().bufferedReader()
                                .let { r -> generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.toList() }
                            if (lines.isEmpty()) return@use
                            val range = lines.firstOrNull { it.startsWith("Range:", true) }
                                ?.substringAfter("bytes=")?.trim()
                            val from = range?.substringBefore('-')?.toIntOrNull() ?: 0
                            val to = range?.substringAfter('-')?.toIntOrNull() ?: (content.size - 1)
                            val out = conn.getOutputStream()
                            val head = if (range == null) "200 OK"
                            else "206 Partial Content\r\nContent-Range: bytes $from-$to/${content.size}"
                            out.write(
                                ("HTTP/1.1 $head\r\nETag: \"one\"\r\nContent-Length: ${to - from + 1}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(),
                            )
                            out.write(content, from, to - from + 1)
                            out.flush()
                        }
                    }
                }
            }
        }
    }

    @Before fun setUp() {
        PrismBridge.coreForTest = null
        Downloads.init(ApplicationProvider.getApplicationContext<Application>(), null)
    }

    @After fun tearDown() {
        PrismBridge.enabled = true
        socket.close()
    }

    private fun finish(name: String): DlStatus {
        val end = System.currentTimeMillis() + 60_000
        while (name in Downloads.active() && System.currentTimeMillis() < end) Thread.sleep(50)
        assertFalse("$name is still running", name in Downloads.active())
        return Downloads.status(name).status
    }

    @Test fun missingCoreFallsBackToKotlinEngine() {
        PrismBridge.enabled = true // core cannot load here: availability -> Unavailable
        Downloads.start(url, "fallback-missing.apk")
        assertEquals(DlStatus.SUCCESSFUL, finish("fallback-missing.apk"))
        assertArrayEquals(content, Downloads.file("fallback-missing.apk")!!.readBytes())
    }

    @Test fun disabledPrismUsesKotlinEngine() {
        PrismBridge.enabled = false
        Downloads.start(url, "fallback-disabled.apk")
        assertEquals(DlStatus.SUCCESSFUL, finish("fallback-disabled.apk"))
        assertArrayEquals(content, Downloads.file("fallback-disabled.apk")!!.readBytes())
    }
}
