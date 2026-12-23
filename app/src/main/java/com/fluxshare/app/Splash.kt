package com.fluxshare.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private fun part(t: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/** 0 photo, 1 document, 2 app, 3 video, 4 music */
@Composable
private fun FileBadge(kind: Int) {
    val color = listOf(0xFF22C55E, 0xFF3B82F6, 0xFFA855F7, 0xFFEF4444, 0xFFF59E0B)[kind]
    Canvas(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(Color(color))) {
        val u = size.width / 58f
        fun rect(x: Float, y: Float, w: Float, h: Float, c: Color = Color.White) =
            drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(3 * u))
        fun shape(vararg p: Float) = drawPath(
            Path().apply {
                moveTo(p[0] * u, p[1] * u)
                for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u)
                close()
            },
            Color.White,
        )
        when (kind) {
            0 -> {
                drawCircle(Color.White, 5 * u, Offset(39 * u, 18 * u))
                shape(10f, 44f, 23f, 24f, 32f, 37f, 37f, 31f, 48f, 44f)
            }
            1 -> {
                rect(16f, 11f, 26f, 36f)
                for (y in listOf(20f, 27f, 34f)) rect(21f, y, 16f, 3f, Color(color))
            }
            2 -> for (x in listOf(14f, 31f)) for (y in listOf(14f, 31f)) rect(x, y, 13f, 13f)
            3 -> shape(20f, 15f, 45f, 29f, 20f, 43f)
            else -> {
                drawCircle(Color.White, 7 * u, Offset(22 * u, 41 * u))
                rect(26f, 14f, 4f, 27f)
                rect(26f, 14f, 17f, 8f)
            }
        }
    }
}

/** Where one flying file starts, drifts to and how it sways. Distances in dp. */
private class Flyer(
    val kind: Int, val startX: Float, val x: Float, val y: Float,
    val delay: Float, val tilt: Float, val phase: Float, val scale: Float,
)

private fun range(from: Float, to: Float) = from + Random.nextFloat() * (to - from)

private fun flyers() = List(12) { i ->
    // one column each (shuffled order in height) keeps them random but not piled up
    Flyer(
        kind = i % 5,
        startX = range(-150f, 150f),
        x = -145f + (i % 6) * 58f + range(-18f, 18f),
        y = (if (i < 6) -150f else 60f) + range(-70f, 70f),
        delay = range(0f, 0.12f),
        tilt = range(-35f, 35f),
        phase = range(0f, 6.28f),
        scale = range(0.7f, 1.05f),
    )
}

/**
 * Files fly up, swaying, gather into the app icon, then the two arrows take off
 * in opposite directions as the app appears. Under 3 s; tap to skip.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }
    val files = remember { flyers() }
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(3000, easing = LinearEasing))
        onDone()
    }
    val t = clock.value
    val density = LocalDensity.current.density
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - part(clock.value, 0.86f, 1f) }
            .background(MaterialTheme.colorScheme.background)
            .clickable { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        val bottom = maxHeight.value / 2 + 60f
        val side = maxWidth.value / 2 + 130f
        files.forEach { f ->
            val rise = part(t, f.delay, f.delay + 0.34f)
            val merge = part(t, 0.44f + f.delay / 3, 0.60f + f.delay / 3)
            Box(
                Modifier.graphicsLayer {
                    val sway = sin(t * 14f + f.phase)
                    val px = f.startX + (f.x - f.startX) * rise + sway * 9f
                    val py = bottom + (f.y - bottom) * rise + cos(t * 11f + f.phase) * 7f
                    translationX = px * (1f - merge) * density
                    translationY = py * (1f - merge) * density
                    rotationZ = (f.tilt + sway * 14f) * (1f - merge)
                    val size = f.scale * (1f - 0.65f * merge)
                    scaleX = size
                    scaleY = size
                    alpha = 1f - part(merge, 0.7f, 1f)
                },
            ) { FileBadge(f.kind) }
        }
        val icon = part(t, 0.54f, 0.68f)
        // arrows keep accelerating until they have left the screen
        val straight = part(t, 0.66f, 0.73f)
        val fly = ((t - 0.73f) / 0.25f).coerceIn(0f, 1f).let { it * it }
        val leave = part(t, 0.80f, 0.93f)
        Box(
            Modifier.size(150.dp).graphicsLayer {
                scaleX = 0.5f + 0.5f * icon
                scaleY = 0.5f + 0.5f * icon
                alpha = icon
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = 1f - leave }
                    .background(Brush.linearGradient(listOf(Color(0xFF6CC0FF), Color(0xFF1A52E0))), RoundedCornerShape(38.dp)),
            )
            // the curved arrows straighten out just before they set off
            listOf(R.drawable.arrow_top to 1f, R.drawable.arrow_bottom to -1f).forEach { (art, way) ->
                // turn blue as the tile behind fades, so they stay visible on white
                val ink = lerp(Color.White, Color(0xFF2B73F0), leave)
                val move = Modifier.requiredSize(210.dp).graphicsLayer { translationX = way * side * fly * density }
                Image(
                    painterResource(art), null,
                    move.graphicsLayer { alpha = 1f - straight },
                    colorFilter = ColorFilter.tint(ink),
                )
                Canvas(move.graphicsLayer { alpha = straight }) {
                    val y = size.height / 2 - way * 24.dp.toPx()
                    fun x(dx: Float) = size.width / 2 + way * dx.dp.toPx()
                    drawLine(ink, Offset(x(-40f), y), Offset(x(14f), y), 16.dp.toPx(), StrokeCap.Round)
                    drawPath(
                        Path().apply {
                            moveTo(x(44f), y)
                            lineTo(x(10f), y - 23.dp.toPx())
                            lineTo(x(10f), y + 23.dp.toPx())
                            close()
                        },
                        ink,
                    )
                }
            }
        }
        Text(
            "FluxShare",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.offset(y = 120.dp).graphicsLayer { alpha = part(clock.value, 0.64f, 0.76f) },
        )
    }
}
