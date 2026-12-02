package com.example.furyai.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Cinematic opening screen, per the owner's script:
 * the Fury eye sits centred on a dark screen, the two mechanical rings
 * counter-rotate like a vault locker unlocking (one left, one right),
 * then the eye flames up with a flash ring and rising embers before
 * the app fades in. Tap anywhere to skip.
 */
@Composable
fun FurySplashScreen(onFinished: () -> Unit) {
    val scope = rememberCoroutineScope()
    var finished by remember { mutableStateOf(false) }
    fun finish() {
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    val outerRotation = remember { Animatable(0f) }
    val innerRotation = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.92f) }
    val glow = remember { Animatable(0.35f) }
    val flash = remember { Animatable(0f) }
    val embers = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }

    val emberSeeds = remember {
        val rng = Random(20261202)
        List(18) {
            EmberSeed(
                angle = rng.nextFloat() * 360f,
                distance = 0.34f + rng.nextFloat() * 0.22f,
                rise = 46f + rng.nextFloat() * 74f,
                drift = -14f + rng.nextFloat() * 28f,
                radius = 2f + rng.nextFloat() * 2.6f,
                warm = rng.nextInt(3)
            )
        }
    }

    LaunchedEffect(Unit) {
        // 1) The emblem settles into the centre of the dark screen.
        launch { emblemScale.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        delay(250)
        // 2) Locker opening: outer ring turns one way, inner ring the other.
        launch { outerRotation.animateTo(150f, tween(1500, easing = FastOutSlowInEasing)) }
        launch { innerRotation.animateTo(-210f, tween(1500, easing = FastOutSlowInEasing)) }
        delay(1550)
        // 3) Flame up: the eye ignites — glow spikes, a flash ring expands,
        //    embers rise, and the emblem pulses once.
        launch { glow.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
        launch { flash.animateTo(1f, tween(800, easing = LinearEasing)) }
        launch { embers.animateTo(1f, tween(900, easing = LinearEasing)) }
        launch {
            emblemScale.animateTo(1.05f, tween(260, easing = FastOutSlowInEasing))
            emblemScale.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
        delay(950)
        // 4) Fade into the app.
        fade.animateTo(0f, tween(320, easing = LinearEasing))
        finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0F))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { scope.launch { finish() } },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(300.dp)
                .graphicsLayer {
                    scaleX = emblemScale.value
                    scaleY = emblemScale.value
                    alpha = fade.value
                }
        ) {
            val c = center
            val r = size.minDimension / 2f

            // Eye glow (breathes up sharply at flame-up).
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF8A00).copy(alpha = 0.55f * glow.value),
                        Color(0xFFFF5A00).copy(alpha = 0.22f * glow.value),
                        Color.Transparent
                    ),
                    center = c,
                    radius = r * (0.52f + 0.30f * glow.value)
                ),
                radius = r * (0.52f + 0.30f * glow.value),
                center = c
            )

            // Outer mechanical ring — rotates clockwise.
            rotate(degrees = outerRotation.value, pivot = c) {
                val ringR = r * 0.97f
                for (i in 0 until 12) {
                    drawArc(
                        color = if (i % 3 == 0) Color(0xFF4A5058) else Color(0xFF33373E),
                        startAngle = i * 30f + 3f,
                        sweepAngle = 24f,
                        useCenter = false,
                        topLeft = Offset(c.x - ringR, c.y - ringR),
                        size = Size(ringR * 2f, ringR * 2f),
                        style = Stroke(width = 13.dp.toPx())
                    )
                }
                for (i in 0 until 24) {
                    val a = Math.toRadians((i * 15).toDouble())
                    val inner = r * 0.885f
                    val outer = r * 0.915f
                    drawLine(
                        color = Color(0xFF3A3F47),
                        start = Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
                        end = Offset(c.x + outer * cos(a).toFloat(), c.y + outer * sin(a).toFloat()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Inner mechanical ring — rotates counter-clockwise.
            rotate(degrees = innerRotation.value, pivot = c) {
                val ringR = r * 0.78f
                for (i in 0 until 8) {
                    drawArc(
                        color = if (i % 2 == 0) Color(0xFF3E434B) else Color(0xFF2A2E35),
                        startAngle = i * 45f + 5f,
                        sweepAngle = 34f,
                        useCenter = false,
                        topLeft = Offset(c.x - ringR, c.y - ringR),
                        size = Size(ringR * 2f, ringR * 2f),
                        style = Stroke(width = 9.dp.toPx())
                    )
                }
                val boltR = r * 0.665f
                for (i in 0 until 6) {
                    val a = Math.toRadians((i * 60 + 20).toDouble())
                    drawCircle(
                        color = Color(0xFF4A5058),
                        radius = 3.dp.toPx(),
                        center = Offset(c.x + boltR * cos(a).toFloat(), c.y + boltR * sin(a).toFloat())
                    )
                }
            }

            // Flame flash ring expanding out of the eye.
            if (flash.value in 0.01f..0.99f) {
                drawCircle(
                    color = Color(0xFFFF7A00).copy(alpha = (1f - flash.value) * 0.8f),
                    radius = r * (0.42f + 0.58f * flash.value),
                    center = c,
                    style = Stroke(width = (3f + 5f * (1f - flash.value)).dp.toPx())
                )
            }

            // The eye: molten iris with a vertical slit pupil.
            val eyeR = r * 0.40f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFD76A),
                        Color(0xFFFF9A1F),
                        Color(0xFFE64A00)
                    ),
                    center = c,
                    radius = eyeR
                ),
                radius = eyeR,
                center = c
            )
            drawCircle(
                color = Color(0xFFFF7A00).copy(alpha = 0.85f),
                radius = eyeR,
                center = c,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawOval(
                color = Color(0xFF0A0A0A),
                topLeft = Offset(c.x - r * 0.065f, c.y - r * 0.26f),
                size = Size(r * 0.13f, r * 0.52f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = r * 0.045f,
                center = Offset(c.x - r * 0.11f, c.y - r * 0.17f)
            )

            // Rising embers during flame-up.
            if (embers.value in 0.01f..0.99f) {
                val p = embers.value
                emberSeeds.forEach { seed ->
                    val a = Math.toRadians(seed.angle.toDouble())
                    val startR = r * seed.distance
                    val x = c.x + startR * cos(a).toFloat() + seed.drift * p
                    val y = c.y + startR * sin(a).toFloat() - seed.rise.dp.toPx() * p
                    val color = when (seed.warm) {
                        0 -> Color(0xFFFFB03A)
                        1 -> Color(0xFFFF6A00)
                        else -> Color(0xFFFFD76A)
                    }
                    drawCircle(
                        color = color.copy(alpha = (1f - p) * 0.95f),
                        radius = seed.radius.dp.toPx() * (1f - p * 0.4f),
                        center = Offset(x, y)
                    )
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
