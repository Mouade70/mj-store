package mj.store.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import com.orion.store.Lang
import com.orion.store.platform.AppTracker
import com.orion.store.platform.Bundles
import com.orion.store.platform.Downloads
import com.orion.store.platform.ResultHost
import com.orion.store.ui.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * MJ Store APK installer sheet — written from zero for v2.0.0.
 * Keeps only the install engine (AppTracker/Bundles/Downloads).
 */
class MjInstallActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    private data class ApkInfo(val file: File, val label: String, val pkg: String, val version: String, val icon: Bitmap?)
    private sealed interface Step {
        data object Reading : Step
        data class Ready(val apk: ApkInfo) : Step
        data class Installing(val apk: ApkInfo) : Step
        data class Done(val apk: ApkInfo) : Step
        data class Failed(val message: String) : Step
    }

    private var step by mutableStateOf<Step>(Step.Reading)
    private var pending: ((Int, Intent?) -> Unit)? = null
    private val results = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        pending?.also { pending = null }?.invoke(r.resultCode, r.data)
    }
    private var previousHost: ((Intent, (Int, Intent?) -> Unit) -> Unit)? = null
    private val tracker by lazy { AppTracker(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        Downloads.attach(applicationContext)
        previousHost = ResultHost.launch
        ResultHost.launch = { i, cb -> pending = cb; results.launch(i) }
        read(intent)
        setContent {
            MjTheme(Store.settings.flow.value.theme) { Sheet() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent); read(intent)
    }

    override fun onDestroy() {
        ResultHost.launch = previousHost
        super.onDestroy()
    }

    private fun read(i: Intent?) {
        val uri = i?.data ?: if (i?.action == Intent.ACTION_SEND)
            @Suppress("DEPRECATION") i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else null
        if (uri == null) { finish(); return }
        step = Step.Reading
        lifecycleScope.launch {
            val apk = withContext(Dispatchers.IO) { runCatching { parse(uri) }.getOrNull() }
            step = apk?.let { Step.Ready(it) }
                ?: Step.Failed("This file can't be installed. It may not be a working APK.")
        }
    }

    private fun parse(uri: Uri): ApkInfo? {
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        val ext = (name ?: uri.toString()).substringAfterLast('.', "apk").lowercase()
            .takeIf { it in setOf("apk", "xapk", "apkm", "apks", "zip") } ?: "apk"
        val f = Downloads.file("Ext_${System.currentTimeMillis()}.$ext") ?: return null
        contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } }
            ?: run { f.delete(); return null }
        val base = Bundles.parts(applicationContext, f).firstOrNull() ?: run { f.delete(); return null }
        val pm = packageManager
        val pi = pm.getPackageArchiveInfo(base.absolutePath, 0) ?: run { f.delete(); return null }
        val ai = pi.applicationInfo?.apply { sourceDir = base.absolutePath; publicSourceDir = base.absolutePath }
        val label = ai?.let { runCatching { it.loadLabel(pm).toString() }.getOrNull() }
            ?.takeIf { it.isNotBlank() && it != pi.packageName }
            ?: name?.substringBeforeLast('.') ?: pi.packageName
        return ApkInfo(
            f, label, pi.packageName, pi.versionName.orEmpty(),
            ai?.let { runCatching { it.loadIcon(pm).toBitmap(160, 160) }.getOrNull() },
        )
    }

    private fun install(apk: ApkInfo) {
        if (!tracker.canRequestInstalls()) {
            step = Step.Failed("Allow MJ Store to install apps, then try again.")
            runCatching { startActivity(tracker.installSettingsIntent()) }
            return
        }
        step = Step.Installing(apk)
        lifecycleScope.launch {
            val err = runCatching { tracker.install(apk.file.name, "system", "") }.exceptionOrNull()
            val info = withContext(Dispatchers.IO) { tracker.appInfo(apk.pkg) }
            step = if (err == null || info.installed) {
                apk.file.delete(); Step.Done(apk)
            } else {
                Step.Failed(err.message ?: "Installation failed.")
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Sheet() {
        val c = LocalMj.current
        Box(
            Modifier.fillMaxSize().background(c.canvas).padding(Mj.Space32),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                when (val s = step) {
                    Step.Reading -> {
                        CircularProgressIndicator(color = Mj.Red)
                        Spacer(Modifier.height(Mj.Space16))
                        Text("Reading package…", color = c.secondary, fontSize = Mj.TextBody)
                    }
                    is Step.Ready -> ApkHeader(s.apk, "Install with MJ Store") {
                        PillButton("Install", Mj.Red, Color.White) { install(s.apk) }
                        Spacer(Modifier.height(Mj.Space12))
                        PillButton("Cancel", c.getBg, c.ink) { s.apk.file.delete(); finish() }
                    }
                    is Step.Installing -> ApkHeader(s.apk, "Installing…") {
                        CircularProgressIndicator(color = Mj.Red)
                    }
                    is Step.Done -> ApkHeader(s.apk, "Installed") {
                        PillButton("Done", Mj.Red, Color.White) { finish() }
                    }
                    is Step.Failed -> {
                        Text("Couldn't install", color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(Mj.Space8))
                        Text(s.message, color = c.secondary, fontSize = Mj.TextBody, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(Mj.Space20))
                        PillButton("Close", c.getBg, c.ink) { finish() }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ApkHeader(apk: ApkInfo, title: String, actions: @androidx.compose.runtime.Composable () -> Unit) {
        val c = LocalMj.current
        if (apk.icon != null) {
            Image(apk.icon.asImageBitmap(), apk.label,
                Modifier.size(92.dp).clip(RoundedCornerShape(Mj.RadiusXl)))
        } else {
            Box(Modifier.size(92.dp).clip(RoundedCornerShape(Mj.RadiusXl)).background(c.cardAlt),
                contentAlignment = Alignment.Center) {
                Text(apk.label.take(1).uppercase(), color = c.secondary, fontSize = Mj.TextDisplay, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(Mj.Space20))
        Text(apk.label, color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Mj.Space4))
        Text("${apk.pkg} · ${apk.version}", color = c.secondary, fontSize = Mj.TextCaption, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Mj.Space8))
        Text(title, color = c.secondary, fontSize = Mj.TextBody)
        Spacer(Modifier.height(Mj.Space24))
        actions()
    }

    @androidx.compose.runtime.Composable
    private fun PillButton(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxWidth().height(Mj.TouchTarget).clip(CircleShape).background(bg)
                .pressScale(label = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = fg, fontSize = Mj.TextBody, fontWeight = FontWeight.Bold) }
    }
}
