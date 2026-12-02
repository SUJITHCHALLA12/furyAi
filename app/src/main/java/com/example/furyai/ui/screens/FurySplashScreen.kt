package com.example.furyai.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.furyai.R
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/** The opening screen uses the shipped Fury logo, with its mechanical tracks unlocking. */
@Composable
fun FurySplashScreen(onFinished: () -> Unit) {
    val scope = rememberCoroutineScope()
    val fade = remember { Animatable(1f) }
    val glow = remember { Animatable(0.25f) }
    val flash = remember { Animatable(0f) }
    val embers = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(1f) }
    val emberSeeds = remember {
        val rng = Random(20261202)
        List(18) {
            EmberSeed(
                angle = rng.nextFloat() * 360f,
                distance = 0.15f + rng.nextFloat() * 0.10f,
                rise = 0.14f + rng.nextFloat() * 0.22f,
                drift = -0.04f + rng.nextFloat() * 0.08f,
                radius = 0.006f + rng.nextFloat() * 0.007f,
                warm = rng.nextInt(3)
            )
        }
    }
    val rotations = rememberInfiniteTransition(label = "fury-lock-rings")
    val outer by rotations.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "outer-ring"
    )
    val second by rotations.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing)),
        label = "second-ring"
    )
    val third by rotations.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(1700, easing = LinearEasing)),
        label = "third-ring"
    )
    val fourth by rotations.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "fourth-ring"
    )

    LaunchedEffect(Unit) {
        // The tracks spin first; then the eye flames up; then fade in the app.
        delay(1500)
        launch { glow.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
        launch { flash.animateTo(1f, tween(800, easing = LinearEasing)) }
        launch { embers.animateTo(1f, tween(900, easing = LinearEasing)) }
        launch {
            emblemScale.animateTo(1.05f, tween(260, easing = FastOutSlowInEasing))
            emblemScale.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
        delay(950)
        fade.animateTo(0f, tween(350, easing = LinearEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090A0D))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    fade.animateTo(0f, tween(180, easing = LinearEasing))
                    onFinished()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .size(320.dp)
                .graphicsLayer {
                    scaleX = emblemScale.value
                    scaleY = emblemScale.value
                    alpha = fade.value
                },
            contentAlignment = Alignment.Center
        ) {
            val logo: Painter = painterResource(R.drawable.fury_logo)
            Image(
                painter = logo,
                contentDescription = "Fury logo",
                modifier = Modifier.fillMaxSize()
            )
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                val unit = size.minDimension
                val tracks = listOf(
                    Triple(outer, .374f, .012f),
                    Triple(second, .326f, .010f),
                    Triple(third, .276f, .008f),
                    Triple(fourth, .226f, .006f)
                )
                tracks.forEachIndexed { index, (angle, radiusFactor, widthFactor) ->
                    rotate(angle, pivot = c) {
                        val radius = unit * radiusFactor
                        val width = unit * widthFactor
                        // Four separated steel highlights make each rotating track read as a gear.
                        for (segment in 0 until 4) {
                            drawArc(
                                color = when (index) {
                                    0 -> Color(0x99FF7439)
                                    1 -> Color(0x99E7A36D)
                                    2 -> Color(0x88FF5B25)
                                    else -> Color(0x99F6C07A)
                                },
                                startAngle = segment * 90f + 8f,
                                sweepAngle = 55f,
                                useCenter = false,
                                topLeft = androidx.compose.ui.geometry.Offset(c.x - radius, c.y - radius),
                                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                                style = Stroke(width)
                            )
                        }
                        // Lock teeth travel with each track, like interlocking tumblers.
                        for (tooth in 0 until 12) {
                            val a = Math.toRadians((tooth * 30).toDouble())
                            val inner = radius - width * 1.4f
                            val outerR = radius + width * 1.4f
                            drawLine(
                                color = Color(0xBBFF9A55),
                                start = androidx.compose.ui.geometry.Offset(
                                    c.x + inner * kotlin.math.cos(a).toFloat(),
                                    c.y + inner * kotlin.math.sin(a).toFloat()
                                ),
                                end = androidx.compose.ui.geometry.Offset(
                                    c.x + outerR * kotlin.math.cos(a).toFloat(),
                                    c.y + outerR * kotlin.math.sin(a).toFloat()
                                ),
                                strokeWidth = (unit * .003f).coerceAtLeast(1f)
                            )
                        }
                    }
                }

                // Flame-up: the eye ignites — glow surge, a flash ring, embers.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF8A00).copy(alpha = 0.55f * glow.value),
                            Color(0xFFFF5A00).copy(alpha = 0.22f * glow.value),
                            Color.Transparent
                        ),
                        center = c,
                        radius = unit * (0.17f + 0.13f * glow.value)
                    ),
                    radius = unit * (0.17f + 0.13f * glow.value),
                    center = c
                )
                if (flash.value in 0.01f..0.99f) {
                    drawCircle(
                        color = Color(0xFFFF7A00).copy(alpha = (1f - flash.value) * 0.8f),
                        radius = unit * (0.15f + 0.38f * flash.value),
                        center = c,
                        style = Stroke(width = unit * 0.012f * (1f - flash.value) + 1f)
                    )
                }
                if (embers.value in 0.01f..0.99f) {
                    val p = embers.value
                    emberSeeds.forEach { seed ->
                        val a = Math.toRadians(seed.angle.toDouble())
                        val startR = unit * seed.distance
                        val x = c.x + startR * cos(a).toFloat() + unit * seed.drift * p
                        val y = c.y + startR * sin(a).toFloat() - unit * seed.rise * p
                        val color = when (seed.warm) {
                            0 -> Color(0xFFFFB03A)
                            1 -> Color(0xFFFF6A00)
                            else -> Color(0xFFFFD76A)
                        }
                        drawCircle(
                            color = color.copy(alpha = (1f - p) * 0.95f),
                            radius = unit * seed.radius * (1f - p * 0.4f),
                            center = androidx.compose.ui.geometry.Offset(x, y)
                        )
                    }
                }
            }
        }
    }
}

private data class EmberSeed(
    val angle: Float,
    val distance: Float,
    val rise: Float,
    val drift: Float,
    val radius: Float,
    val warm: Int
)
