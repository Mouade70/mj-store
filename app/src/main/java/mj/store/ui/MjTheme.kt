package mj.store.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.orion.store.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext

/**
 * MJ Store design tokens — written from zero for v2.0.0.
 *
 * Measurements (Copy Any UI / Apple HIG method, original MJ identity):
 * 20dp page margins, 34sp large title, 22sp section title, 17sp headline,
 * 15sp body, 13sp subhead, 12sp caption; 44dp minimum touch targets;
 * 62dp chart artwork, 54dp row artwork; cards 22dp radius, artwork 14dp
 * squircle radius, pills fully round; Liquid Glass only on floating chrome
 * (tab bar, search field, detail back button) — content stays solid.
 * Canvas #F5F5F7 light / #000000 dark, ink #1D1D1F, accent MJ red #E31B23,
 * link blue #0071E3. No purple anywhere. No emoji icons.
 */
object Mj {
    val Red = Color(0xFFE31B23)
    val Blue = Color(0xFF0071E3)
    // Measured tokens (390x844 reference): one spacing scale everywhere.
    val Margin = 16.dp          // page margin
    val TitleSize = 28.sp       // large title
    val SectionSize = 20.sp     // section title
    val CardRadius = 16.dp
    val ArtSize = 56.dp         // chart/row artwork
    val ArtRadius = 12.dp
    val TabHeight = 64.dp
    val TabRadius = 32.dp
    val TabMargin = 16.dp
    val GetHeight = 32.dp
    val BottomPadding = 112.dp  // >= tab footprint (64+14) + breathing room
}

data class MjColors(
    val dark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardAlt: Color,
    val ink: Color,
    val secondary: Color,
    val tertiary: Color,
    val hairline: Color,
    val glass: Color,
    val glassBorder: Color,
    val pillBg: Color,
    val getBg: Color,
    val getInk: Color,
    val chipBg: Color,
)

val LocalMj = staticCompositionLocalOf<MjColors> { error("MjTheme missing") }

private val Light = MjColors(
    dark = false,
    canvas = Color(0xFFF5F5F7), card = Color(0xFFFFFFFF), cardAlt = Color(0xFFECECF0),
    ink = Color(0xFF1D1D1F), secondary = Color(0xFF6E6E73), tertiary = Color(0xFFAEAEB2),
    // Glass is near-opaque (95%): content scrolling behind the tab bar must
    // never be readable through it (v3.0.0 screenshot bug at 72% alpha).
    hairline = Color(0x1A000000), glass = Color(0xF2FFFFFF), glassBorder = Color(0x1F000000),
    pillBg = Color(0xFF1D1D1F), getBg = Color(0xFFE8E8ED), getInk = Color(0xFF0071E3),
    chipBg = Color(0xFFE8E8ED),
)
// Polished dark (v3.1.0): layered blue-black surfaces instead of flat pure
// black, brighter secondary text, near-opaque glass. Light stays default.
private val Dark = MjColors(
    dark = true,
    canvas = Color(0xFF0B0B10), card = Color(0xFF1B1B22), cardAlt = Color(0xFF282833),
    ink = Color(0xFFF7F7FA), secondary = Color(0xFFA9A9B6), tertiary = Color(0xFF747482),
    hairline = Color(0x2EFFFFFF), glass = Color(0xF21B1B22), glassBorder = Color(0x40FFFFFF),
    pillBg = Color(0xFFF5F5F7), getBg = Color(0xFF2E2E3A), getInk = Color(0xFF6CB8FF),
    chipBg = Color(0xFF26262F),
)

@Composable
fun MjTheme(themeSetting: String, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (themeSetting) {
        "dark", "dusk", "oled" -> true
        "system" -> isSystemInDarkTheme()
        else -> false
    }
    val c = if (dark) Dark else Light
    val ctx = LocalContext.current
    // Dynamic theming (Material You) as base, MJ red stays the brand accent.
    val dynamic = if (dynamicColor && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else null
    val scheme = if (dark) (dynamic ?: darkColorScheme()).copy(
        primary = Mj.Red, background = c.canvas, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, onSurfaceVariant = c.secondary,
    ) else (dynamic ?: lightColorScheme()).copy(
        primary = Mj.Red, background = c.canvas, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, onSurfaceVariant = c.secondary,
    )
    val type = Typography(
        displayLarge = mjText(28, FontWeight.Bold, 34, -0.5f),
        headlineMedium = mjText(20, FontWeight.Bold, 25, -0.3f),
        titleMedium = mjText(16, FontWeight.SemiBold, 21, -0.2f),
        bodyLarge = mjText(16, FontWeight.Normal, 22, -0.2f),
        bodyMedium = mjText(14, FontWeight.Normal, 19, -0.1f),
        bodySmall = mjText(12, FontWeight.Normal, 16, 0f),
        labelSmall = mjText(11, FontWeight.SemiBold, 14, 0.1f),
    )
    CompositionLocalProvider(LocalMj provides c, LocalTextStyle provides type.bodyMedium) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}

/**
 * SF Pro-style typography, honestly: Apple SF fonts are licensed only for
 * designing apps for Apple platforms and may not be redistributed in an
 * Android APK. MJ Store therefore bundles Inter Variable (SIL OFL 1.1,
 * docs/Inter-OFL.txt) — the closest licensed geometric-humanist sans —
 * tuned to SF metrics: tight tracking at display sizes (-0.5sp at 28sp,
 * like SF Display), near-zero at body sizes (SF Text), 1.21-1.36 line
 * heights, tabular-friendly numerals via Inter defaults. Arabic falls
 * back to the system font automatically (Inter has no Arabic glyphs).
 */
@OptIn(ExperimentalTextApi::class)
val MjFontFamily = FontFamily(
    Font(R.font.inter_var, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.Setting("opsz", 14f))),
    Font(R.font.inter_var, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.Setting("opsz", 14f))),
    Font(R.font.inter_var, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600), FontVariation.Setting("opsz", 20f))),
    Font(R.font.inter_var, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.Setting("opsz", 28f))),
)

private fun mjText(size: Int, weight: FontWeight, line: Int, tracking: Float) = TextStyle(
    fontFamily = MjFontFamily, fontWeight = weight,
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = tracking.sp,
)
