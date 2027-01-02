package app.prism.mobile

import android.content.Context
import android.system.Os

/**
 * JNI shim for Prism's Rust core (`crates/prism-mobile/src/android.rs`).
 *
 * The package and class name are NOT a choice: the native symbol exported by
 * `libprism_mobile.so` is `Java_app_prism_mobile_PrismNative_init`, so the
 * `external fun init` must be declared by exactly `app.prism.mobile.PrismNative`
 * or the core's TLS certificate check never gets the app context and every
 * HTTPS download fails. This mirrors Prism's own Android app
 * (`mobile/android/.../PrismNative.kt`, MIT, see CREDITS.md).
 *
 * Declaring this class is harmless when the .so is absent: nothing here runs
 * until [load] is called, and the caller (`mj.store.prism.PrismBridge`)
 * catches [UnsatisfiedLinkError] and falls back to MJ Store's Kotlin engine.
 */
object PrismNative {
    /** Gives the core's certificate check the app's context. Before the first connection. */
    @JvmStatic
    private external fun init(context: Context)

    /** Loads the core's library. Slow (tens of milliseconds), so never on the main thread. */
    fun load(context: Context) {
        folders(context.applicationContext)
        System.loadLibrary("prism_mobile")
        init(context.applicationContext)
    }

    /**
     * Libraries inside the core ask the system for a home and a temporary
     * folder. An app has no home, and on older Androids no temporary folder
     * either. Before anything of the core runs: it is read by every thread.
     */
    private fun folders(context: Context) {
        val home = context.filesDir.resolve("home").apply { mkdirs() }
        Os.setenv("HOME", home.path, true)
        if (System.getenv("TMPDIR").isNullOrEmpty()) Os.setenv("TMPDIR", context.cacheDir.path, true)
    }
}
