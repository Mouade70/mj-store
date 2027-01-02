package mj.store.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext

/**
 * MJ Store design tokens v5 — the single source of truth for every screen
 * (Today / Apps / Games / TV / Search / Library / Detail / Settings).
 * Screens must reference these tokens, never raw dp/sp literals.
 *
 * Spacing scale 4-40dp, type scale 32/28/22/18/15/13/12sp (Inter, OFL,
 * tuned to SF metrics — see [MjFontFamily]), radii 8/12/16/20/24/28,
 * artwork 40/48/56/72/104dp, navigation bar 64dp, minimum touch target
 * 48dp (visual pills may be smaller, their hit area never is).
 * Liquid Glass only on floating chrome; content stays solid. MJ red
 * accent, blue links, no purple, no emoji icons. Light/dark/dynamic
 * color and RTL are handled here and in [MjLayout], not per screen.
 */
object Mj {
    val Red = Color(0xFFE31B23)
    val Blue = Color(0xFF0071E3)

    // Spacing scale (4-40dp).
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space32 = 32.dp
    val Space40 = 40.dp
    val Margin = Space16            // page margin, every screen

    // Type scale (sp): display / title / section / subhead / body / caption / footnote.
    val TextDisplay = 32.sp
    val TextTitle = 28.sp
    val TextSection = 22.sp
    val TextSubhead = 18.sp
    val TextBody = 15.sp
    val TextCaption = 13.sp
    val TextFootnote = 12.sp
    val TitleSize = TextTitle
    val SectionSize = TextSection

    // Radii.
    val RadiusXs = 8.dp
    val RadiusS = 12.dp
    val RadiusM = 16.dp
    val RadiusL = 20.dp
    val RadiusXl = 24.dp
    val RadiusSheet = 28.dp
    val RadiusPill = 999.dp
    val CardRadius = RadiusL
    val ArtRadius = RadiusS

    // Artwork sizes.
    val ArtXs = 40.dp
    val ArtSmall = 48.dp
    val ArtSize = 56.dp             // chart/row artwork
    val ArtLarge = 72.dp            // hero artwork
    val ArtDetail = 104.dp          // detail header artwork
    val HeroHeightCompact = 112.dp  // compact hero art band (v5.3, was 128dp)
    val HeroHeightWide = 152.dp
    val ScreenshotWidth = 216.dp
    val ScreenshotHeight = 384.dp

    // Navigation + touch.
    val NavHeight = 64.dp           // floating bottom bar height
    val NavRadius = 32.dp
    val NavMargin = Space16
    val NavBottomGap = 14.dp        // gap between bar and safe-area bottom
    val RailWidth = 88.dp           // medium/expanded navigation rail
    val TouchTarget = 48.dp         // minimum hit area, every control
    val GetHeight = 32.dp           // GET pill visual height (hit area 48dp)
    val IconSize = 22.dp
    val IconSizeSmall = 18.dp

    // Adaptive breakpoints (window width) + centered content caps.
    val BreakpointMedium = 600.dp
    val BreakpointExpanded = 840.dp
    val ContentMaxMedium = 840.dp
    val ContentMaxExpanded = 1040.dp

    /** Static fallback; live value comes from [MjLayout.bottomPadding]. */
    val BottomPadding = NavHeight + NavBottomGap + Space24
}

/** Window-size classes driving the adaptive shell. */
enum class MjWindowClass { COMPACT, MEDIUM, EXPANDED }

/**
 * Adaptive layout state computed once in the root (BoxWithConstraints +
 * window insets) and read by every screen: compact gets the floating
 * bottom bar, medium/expanded get a navigation rail and centered
 * max-width content, grids widen with the window, and bottom content
 * padding always clears the floating chrome (bar + safe area + OTA
 * banner) so nothing is ever hidden underneath it.
 */
data class MjLayout(
    val windowClass: MjWindowClass = MjWindowClass.COMPACT,
    val columns: Int = 1,
    val contentMaxWidth: Dp = Dp.Infinity,
    val bottomPadding: Dp = Mj.BottomPadding,
    val detailBottomPadding: Dp = Mj.Space32,
    /**
     * Status-bar inset, read ONCE in the root and capped (v5.3). Screens pad
     * by this instead of each calling statusBarsPadding(): nested surfaces
     * (Detail over Today, Settings over Library) can no longer stack insets,
     * cutout-inflated insets cannot push the masthead halfway down the
     * screen, and with the immersive bar hidden this is 0 so the compact
     * header sits at the top instead of under a phantom bar.
     */
    val topPadding: Dp = 0.dp,
) {
    val compact get() = windowClass == MjWindowClass.COMPACT
    val heroHeight get() = if (compact) Mj.HeroHeightCompact else Mj.HeroHeightWide

    companion object {
        fun forWidth(width: Dp, bottomInset: Dp, otaBannerVisible: Boolean, topInset: Dp = 0.dp): MjLayout {
            val cls = when {
                width >= Mj.BreakpointExpanded -> MjWindowClass.EXPANDED
                width >= Mj.BreakpointMedium -> MjWindowClass.MEDIUM
                else -> MjWindowClass.COMPACT
            }
            val banner = if (otaBannerVisible) 88.dp else 0.dp
            return MjLayout(
                windowClass = cls,
                columns = when (cls) {
                    MjWindowClass.COMPACT -> 1
                    MjWindowClass.MEDIUM -> 2
                    MjWindowClass.EXPANDED -> 3
                },
                contentMaxWidth = when (cls) {
                    MjWindowClass.COMPACT -> Dp.Infinity
                    MjWindowClass.MEDIUM -> Mj.ContentMaxMedium
                    MjWindowClass.EXPANDED -> Mj.ContentMaxExpanded
                },
                bottomPadding = if (cls == MjWindowClass.COMPACT)
                    Mj.NavHeight + Mj.NavBottomGap + bottomInset + Mj.Space24 + banner
                else Mj.Space32 + bottomInset + banner,
                detailBottomPadding = Mj.Space32 + bottomInset,
                topPadding = topInset.coerceIn(0.dp, MAX_TOP_INSET),
            )
        }
    }
}

/** Tallest status-bar space the masthead will ever reserve (cutout OEMs). */
val MAX_TOP_INSET = 36.dp

val LocalMjLayout = staticCompositionLocalOf { MjLayout() }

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

// v5.3 editorial: warm paper canvas, ink-black text, MJ red masthead.
// Deliberately not the v5.2 cool-grey App Store clone.
private val Light = MjColors(
    dark = false,
    canvas = Color(0xFFF7F3EC), card = Color(0xFFFFFFFF), cardAlt = Color(0xFFEEE7DA),
    ink = Color(0xFF191613), secondary = Color(0xFF6F675C), tertiary = Color(0xFFB3A996),
    // Glass is near-opaque (95%): content scrolling behind the tab bar must
    // never be readable through it (v3.0.0 screenshot bug at 72% alpha).
    hairline = Color(0x1F191613), glass = Color(0xF7FFFCF6), glassBorder = Color(0x24191613),
    pillBg = Color(0xFFE31B23), getBg = Color(0xFFF3E9DC), getInk = Color(0xFFC8102E),
    chipBg = Color(0xFFEEE7DA),
)
// Polished dark (v3.1.0): layered blue-black surfaces instead of flat pure
// black, brighter secondary text, near-opaque glass. Light stays default.
private val Dark = MjColors(
    dark = true,
    canvas = Color(0xFF14110E), card = Color(0xFF211C17), cardAlt = Color(0xFF2E2821),
    ink = Color(0xFFFAF5EC), secondary = Color(0xFFB8AC9C), tertiary = Color(0xFF7E7466),
    hairline = Color(0x2EFFFFFF), glass = Color(0xF2211C17), glassBorder = Color(0x40FFFFFF),
    pillBg = Color(0xFFE31B23), getBg = Color(0xFF33291F), getInk = Color(0xFFFF8A7A),
    chipBg = Color(0xFF2E2821),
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
        displayLarge = mjText(32, FontWeight.Bold, 38, -0.6f),
        headlineLarge = mjText(28, FontWeight.Bold, 34, -0.5f),
        headlineMedium = mjText(22, FontWeight.Bold, 28, -0.3f),
        titleLarge = mjText(18, FontWeight.SemiBold, 24, -0.2f),
        titleMedium = mjText(15, FontWeight.SemiBold, 20, -0.1f),
        bodyLarge = mjText(15, FontWeight.Normal, 21, -0.1f),
        bodyMedium = mjText(15, FontWeight.Normal, 21, -0.1f),
        bodySmall = mjText(13, FontWeight.Normal, 18, 0f),
        labelMedium = mjText(13, FontWeight.SemiBold, 18, 0f),
        labelSmall = mjText(12, FontWeight.SemiBold, 16, 0.1f),
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(Mj.RadiusXs),
        small = RoundedCornerShape(Mj.RadiusS),
        medium = RoundedCornerShape(Mj.RadiusM),
        large = RoundedCornerShape(Mj.RadiusL),
        extraLarge = RoundedCornerShape(Mj.RadiusSheet),
    )
    CompositionLocalProvider(LocalMj provides c, LocalTextStyle provides type.bodyMedium) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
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
