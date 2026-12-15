package com.devekene.bit.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devekene.bit.R
import com.devekene.bit.ui.theme.BitPurple
import com.devekene.bit.ui.theme.BitPurpleBright
import com.devekene.bit.ui.theme.BitPurpleContainer
import com.devekene.bit.ui.theme.BitWhite
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashComplete: () -> Unit
) {
    val logoScale = remember { Animatable(0.68f) }
    val sweepProgress = remember { Animatable(0f) }
    var showWordmark by remember { mutableStateOf(false) }
    var showBadge by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "splash_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val eqPhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_phase"
    )

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 360f)
        )
        showWordmark = true
        delay(180L)
        showBadge = true
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing)
        )
        delay(180L)
        onSplashComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BitWhite)
            .systemBarsPadding()
            .testTag("splash_screen")
    ) {
        // Subtle ambient lavender radial halo behind center emblem
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.43f)
            val maxRadius = size.minDimension * 0.56f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        BitPurpleContainer.copy(alpha = 0.72f),
                        BitPurpleContainer.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Concentric geometric signal rings
            drawCircle(
                color = BitPurple.copy(alpha = 0.08f),
                radius = (size.minDimension * 0.25f) * pulseScale,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = BitPurpleBright.copy(alpha = 0.05f),
                radius = (size.minDimension * 0.36f) * pulseScale,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Animated Waveform + Brand Squircle Emblem
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                SplashEqualizerCluster(phase = eqPhase, mirrored = false)
                Spacer(modifier = Modifier.width(18.dp))

                Surface(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(logoScale.value),
                    shape = RoundedCornerShape(30.dp),
                    color = BitPurple,
                    shadowElevation = 14.dp
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val cx = w / 2f

                        // Waveform vertical bars on top half
                        val barHeights = listOf(0.16f, 0.28f, 0.36f, 0.28f, 0.16f)
                        val barWidth = w * 0.068f
                        val gap = w * 0.048f
                        val totalBarsWidth = barHeights.size * barWidth + (barHeights.size - 1) * gap
                        val startX = cx - totalBarsWidth / 2f
                        val waveCenterY = h * 0.41f

                        barHeights.forEachIndexed { idx, frac ->
                            val bh = h * frac
                            val bx = startX + idx * (barWidth + gap)
                            drawRoundRect(
                                color = BitWhite,
                                topLeft = Offset(bx, waveCenterY - bh / 2f),
                                size = Size(barWidth, bh),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                        }

                        // Crisp downward download chevron below waveform
                        val arrowTopY = h * 0.57f
                        val arrowTipY = h * 0.78f
                        val wingHalf = w * 0.17f

                        val arrowPath = Path().apply {
                            moveTo(cx - wingHalf, arrowTopY)
                            lineTo(cx + wingHalf, arrowTopY)
                            lineTo(cx, arrowTipY)
                            close()
                        }
                        drawPath(arrowPath, color = BitWhite)
                    }
                }

                Spacer(modifier = Modifier.width(18.dp))
                SplashEqualizerCluster(phase = eqPhase, mirrored = true)
            }

            Spacer(modifier = Modifier.height(28.dp))

            AnimatedVisibility(
                visible = showWordmark,
                enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 4 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.splash_tagline),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedVisibility(
                visible = showBadge,
                enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 3 }
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.splash_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1.2f))

            // Smooth bottom progress sweep
            Column(
                modifier = Modifier.fillMaxWidth(0.68f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(sweepProgress.value.coerceAtLeast(0.06f))
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(BitPurple, BitPurpleBright)
                                )
                            )
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Initializing local media engine",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SplashEqualizerCluster(phase: Float, mirrored: Boolean) {
    val heights = if (mirrored) {
        listOf(34.dp, 20.dp, 12.dp)
    } else {
        listOf(12.dp, 20.dp, 34.dp)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEachIndexed { idx, baseHeight ->
            val factor = 0.65f + 0.35f * if (idx % 2 == 0) phase else (1f - phase)
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(baseHeight * factor)
                    .clip(CircleShape)
                    .background(BitPurple.copy(alpha = 0.28f + 0.14f * idx))
            )
        }
    }
}
