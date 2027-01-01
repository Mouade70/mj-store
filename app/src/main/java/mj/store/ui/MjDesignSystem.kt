package mj.store.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition

/**
 * MJ Design System v3 — Material 3 is only the technical base.
 * Apple Editorial + Liquid Glass: glass only on floating chrome (tab bar,
 * sheets, pills), editorial content solid, spring motion, dynamic accent.
 * Custom Compose drawing + RenderEffect blur on API 31+ (fallback: tint).
 */
fun Modifier.mjGlass(radius: Dp, tint: Color, border: Color): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(tint.copy(alpha = (tint.alpha + 0.18f).coerceAtMost(1f)), tint)
            )
        )
        .border(0.7.dp, border, shape)
}

/** Liquid Glass note: real backdrop blur needs content capture and janks
 *  over scrolling lists, so MJ glass = near-opaque layered tint/gradient/
 *  hairline (95% alpha) over a canvas scrim — text behind floating chrome
 *  is never readable. */

/** Animated MJ logo — ready-made Airbnb Lottie runtime (Apache-2.0, see
 *  CREDITS.md) playing the shipped mj_logo_animation.json asset, instead of
 *  hand-drawn Canvas strokes. Launcher icons cannot animate on Android;
 *  splash uses the same mark via core-splashscreen. */
@Composable
fun MjAnimatedLogo(size: Dp = 96.dp, loop: Boolean = true) {
    val composition by rememberLottieComposition(
        LottieCompositionSpec.Asset("mj_logo_animation.json")
    )
    val progress by animateLottieCompositionAsState(
        composition,
        iterations = if (loop) LottieConstants.IterateForever else 1,
        isPlaying = composition != null,
    )
    Box(
        Modifier.size(size).clearAndSetSemantics { contentDescription = "MJ Store" }
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(Color(0xFF0A0A0C), Color(0xFF1C1C22)))),
        contentAlignment = Alignment.Center,
    ) {
        if (composition != null) {
            LottieAnimation(composition, { progress }, Modifier.size(size * 0.92f))
        } else {
            Text("MJ", color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.34f).sp)
        }
    }
}

/** Loading: Lottie MJ logo + shimmering editorial skeleton rows. */
@Composable
fun MjLoadingState(title: String = "Loading the catalog…") {
    val c = LocalMj.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        -1f, 2f,
        infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "x",
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Mj.Margin, vertical = Mj.Space40),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MjAnimatedLogo(88.dp)
        Spacer(Modifier.height(Mj.Space20))
        Text(title, color = c.ink, fontSize = Mj.TextSubhead, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Mj.Space8))
        Text("MJ Store", color = c.secondary, fontSize = Mj.TextBody)
        Spacer(Modifier.height(Mj.Space32))
        repeat(4) { i ->
            Box(
                Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(Mj.RadiusM))
                    .background(c.card)
            ) {
                Box(
                    Modifier.fillMaxWidth(0.45f).height(64.dp)
                        .graphicsLayer { translationX = x * 700f }
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, c.cardAlt.copy(alpha = .8f), Color.Transparent)
                            )
                        )
                )
            }
            Spacer(Modifier.height(Mj.Space12))
        }
    }
}

@Composable
fun MjEmptyState(title: String, body: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = LocalMj.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Mj.Space40, vertical = Mj.Space40),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MjAnimatedLogo(76.dp)
        Spacer(Modifier.height(Mj.Space20))
        Text(title, color = c.ink, fontSize = Mj.TextSection, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(Mj.Space8))
        Text(body, color = c.secondary, fontSize = Mj.TextBody, textAlign = TextAlign.Center, lineHeight = 21.sp)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(Mj.Space20))
            MjPrimaryButton(action, onAction)
        }
    }
}

@Composable
fun MjPrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.height(Mj.TouchTarget).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Mj.Red, Color(0xFFFF3B47))))
            .pressScale(label = label, onClick = onClick)
            .padding(horizontal = Mj.Space32),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = Mj.TextBody) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MjSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalMj.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        shape = RoundedCornerShape(topStart = Mj.RadiusSheet, topEnd = Mj.RadiusSheet),
        dragHandle = {
            Box(
                Modifier.padding(top = Mj.Space12).size(width = Mj.ArtXs, height = 5.dp)
                    .clip(CircleShape).background(c.tertiary.copy(alpha = .55f))
            )
        },
    ) { content() }
}

/** First-run onboarding sheet with animated logo. */
@Composable
fun MjOnboarding(onDone: () -> Unit) {
    val c = LocalMj.current
    MjSheet(onDismiss = onDone) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Mj.Space32).padding(bottom = Mj.Space40),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(Mj.Space20))
            MjAnimatedLogo(112.dp)
            Spacer(Modifier.height(Mj.Space24))
            Text("Welcome to MJ Store", color = c.ink, fontSize = Mj.TextTitle,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Mj.Space8))
            Text(
                "Apps, games, movies, music, developer tools, customization and TV — " +
                    "one editorial store, made by Mouade.",
                color = c.secondary, fontSize = Mj.TextBody, lineHeight = 21.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Mj.Space24))
            MjPrimaryButton("Start Exploring", onDone, Modifier.fillMaxWidth())
        }
    }
}
