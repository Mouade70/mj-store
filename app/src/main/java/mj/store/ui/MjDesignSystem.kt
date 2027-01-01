package mj.store.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
 *  over scrolling lists, so MJ glass = layered tint/gradient/hairline. */

/** Animated MJ logo — geometric M/J bag strokes draw in, handle springs.
 *  This is the in-app animated identity (launcher icons cannot animate on
 *  Android; splash uses the same mark via core-splashscreen). */
@Composable
fun MjAnimatedLogo(size: Dp = 96.dp, loop: Boolean = true) {
    val transition = rememberInfiniteTransition(label = "mj-logo")
    val t by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (loop) 2600 else 900, easing = LinearEasing),
            if (loop) RepeatMode.Reverse else RepeatMode.Restart,
        ), label = "draw",
    )
    val c = LocalMj.current
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(Color(0xFF0A0A0C), Color(0xFF1C1C22)))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.72f)) {
            val w = this.size.width; val h = this.size.height
            val stroke = w * 0.085f
            val p = t.coerceIn(0f, 1f)
            // Bag body
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFD9D9E3))),
                topLeft = Offset(w * 0.14f, h * 0.30f),
                size = Size(w * 0.72f, h * 0.60f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = Stroke(width = stroke),
            )
            // Handle arc (draws with progress)
            drawArc(
                color = Mj.Red, startAngle = 180f, sweepAngle = 180f * p,
                useCenter = false,
                topLeft = Offset(w * 0.30f, h * 0.08f),
                size = Size(w * 0.40f, h * 0.36f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // M strokes
            val m = Path().apply {
                moveTo(w * 0.30f, h * 0.72f); lineTo(w * 0.30f, h * 0.48f)
                lineTo(w * 0.44f, h * 0.62f); lineTo(w * 0.56f, h * 0.48f)
                lineTo(w * 0.56f, h * 0.72f)
            }
            drawPath(m, Mj.Red, style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round))
            // J dot + stem
            drawLine(
                Color.White, Offset(w * 0.70f, h * 0.48f), Offset(w * 0.70f, h * 0.68f),
                strokeWidth = stroke * 0.9f, cap = StrokeCap.Round,
            )
            drawArc(
                color = Color.White, startAngle = 0f, sweepAngle = 180f * p, useCenter = false,
                topLeft = Offset(w * 0.58f, h * 0.56f), size = Size(w * 0.24f, h * 0.24f),
                style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round),
            )
            if (c.dark) drawCircle(Mj.Red.copy(alpha = 0.18f), radius = w * 0.46f, center = center)
        }
    }
}

/** Lottie-style loading: animated logo + shimmering editorial skeleton rows.
 *  (Lottie runtime added when dependency resolves; this Canvas equivalent
 *  keeps APK lean and never blocks on a JSON parse.) */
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
        Modifier.fillMaxWidth().padding(horizontal = Mj.Margin, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MjAnimatedLogo(88.dp)
        Spacer(Modifier.height(20.dp))
        Text(title, color = c.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("MJ Store", color = c.secondary, fontSize = 14.sp)
        Spacer(Modifier.height(28.dp))
        repeat(4) { i ->
            Box(
                Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(18.dp))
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
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun MjEmptyState(title: String, body: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = LocalMj.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MjAnimatedLogo(76.dp)
        Spacer(Modifier.height(18.dp))
        Text(title, color = c.ink, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = c.secondary, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            MjPrimaryButton(action, onAction)
        }
    }
}

@Composable
fun MjPrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Mj.Red, Color(0xFFFF3B47))))
            .pressScale(onClick)
            .padding(horizontal = 30.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MjSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalMj.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 10.dp).size(width = 40.dp, height = 5.dp)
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
            Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(18.dp))
            MjAnimatedLogo(112.dp)
            Spacer(Modifier.height(22.dp))
            Text("Welcome to MJ Store", color = c.ink, fontSize = 28.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                "Apps, games, movies, music, developer tools, customization and TV — " +
                    "one editorial store, made by Mouade.",
                color = c.secondary, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            MjPrimaryButton("Start Exploring", onDone, Modifier.fillMaxWidth())
        }
    }
}
