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
import androidx.compose.ui.text.font.FontFamily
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
    val Margin = 20.dp          // page margin
    val TitleSize = 34.sp       // large title
    val SectionSize = 22.sp     // section title
    val CardRadius = 22.dp
    val ArtSize = 58.dp         // chart/row artwork
    val ArtRadius = 14.dp
    val TabHeight = 64.dp
    val TabRadius = 32.dp
    val TabMargin = 16.dp
    val GetHeight = 32.dp
    val BottomPadding = 140.dp  // >= tab footprint (64+14) + breathing room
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
fun MjTheme(themeSetting: String, content: @Composable () -> Unit) {
    val dark = when (themeSetting) {
        "dark", "dusk", "oled" -> true
        "system" -> isSystemInDarkTheme()
        else -> false
    }
    val c = if (dark) Dark else Light
    val ctx = LocalContext.current
    // Dynamic theming (Material You) as base, MJ red stays the brand accent.
    val dynamic = if (Build.VERSION.SDK_INT >= 31) {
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
        displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.4).sp),
        headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 17.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 17.sp),
        labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    )
    CompositionLocalProvider(LocalMj provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
