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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.furyai.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Cinematic opening screen, per the owner's script, using the owner's own
 * logo artwork (drawables split from the logo image):
 * the logo sits centred on a dark screen, its two mechanical ring layers
 * counter-rotate like a vault locker unlocking (outer one way, inner the
 * other), then the eye flames up — glow spike, flash ring, rising embers —
 * before the app fades in. Tap anywhere to skip.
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
    val emblemScale = remember { Animatable(0.94f) }
    val glow = remember { Animatable(0.25f) }
    val flash = remember { Animatable(0f) }
    val embers = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }

    val emberSeeds = remember {
        val rng = Random(20261202)
        List(18) {
            EmberSeed(
                angle = rng.nextFloat() * 360f,
                distance = 0.30f + rng.nextFloat() * 0.20f,
                rise = 46f + rng.nextFloat() * 74f,
                drift = -14f + rng.nextFloat() * 28f,
                radius = 2f + rng.nextFloat() * 2.6f,
                warm = rng.nextInt(3)
            )
        }
    }

    LaunchedEffect(Unit) {
        // 1) The logo settles into the centre of the dark screen.
        launch { emblemScale.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        delay(250)
        // 2) Locker opening: the outer ring layer turns one way, the inner
        //    ring layer turns the other.
        launch { outerRotation.animateTo(24f, tween(1500, easing = FastOutSlowInEasing)) }
        launch { innerRotation.animateTo(-34f, tween(1500, easing = FastOutSlowInEasing)) }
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
        Box(
            modifier = Modifier
                .size(300.dp)
                .graphicsLayer {
                    scaleX = emblemScale.value
                    scaleY = emblemScale.value
                    alpha = fade.value
                }
        ) {
            // The logo with its ring bands removed (they rotate above it).
            Image(
                painter = painterResource(R.drawable.splash_base),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            // Inner mechanical ring layer — rotates counter-clockwise.
            Image(
                painter = painterResource(R.drawable.splash_ring_inner),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = innerRotation.value }
            )
            // Outer mechanical ring layer — rotates clockwise.
            Image(
                painter = painterResource(R.drawable.splash_ring_outer),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = outerRotation.value }
            )

            // Glow, flash ring and embers over the eye (the eye sits at the
            // centre of the logo artwork).
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = center
                val r = size.minDimension / 2f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF8A00).copy(alpha = 0.55f * glow.value),
                            Color(0xFFFF5A00).copy(alpha = 0.22f * glow.value),
                            Color.Transparent
                        ),
                        center = c,
                        radius = r * (0.34f + 0.30f * glow.value)
                    ),
                    radius = r * (0.34f + 0.30f * glow.value),
                    center = c
                )

                if (flash.value in 0.01f..0.99f) {
                    drawCircle(
                        color = Color(0xFFFF7A00).copy(alpha = (1f - flash.value) * 0.8f),
                        radius = r * (0.30f + 0.65f * flash.value),
                        center = c,
                        style = Stroke(width = (3f + 5f * (1f - flash.value)).dp.toPx())
                    )
                }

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
}

private data class EmberSeed(
    val angle: Float,
    val distance: Float,
    val rise: Float,
    val drift: Float,
    val radius: Float,
    val warm: Int
)
