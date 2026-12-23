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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

/**
 * Files rise from the bottom, merge into the app icon, the two arrows move
 * apart in opposite directions, then the app fades in. About 2 s; tap to skip.
 */
@Composable
fun Splash(onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(1f, tween(2200, easing = LinearEasing))
        onDone()
    }
    val t = clock.value
    val density = LocalDensity.current.density
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - part(clock.value, 0.88f, 1f) }
            .background(MaterialTheme.colorScheme.background)
            .clickable { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        val bottom = maxHeight.value / 2 + 60f
        // resting spots around the centre before merging (dp)
        val spots = listOf(-120f to -40f, -62f to -112f, 0f to -138f, 62f to -112f, 120f to -40f)
        spots.forEachIndexed { i, (sx, sy) ->
            val rise = part(t, i * 0.025f, 0.30f + i * 0.025f)
            val merge = part(t, 0.40f, 0.58f)
            Box(
                Modifier.graphicsLayer {
                    translationX = sx * rise * (1f - merge) * density
                    translationY = (bottom + (sy - bottom) * rise) * (1f - merge) * density
                    val size = 1f - 0.6f * merge
                    scaleX = size
                    scaleY = size
                    alpha = 1f - part(t, 0.52f, 0.60f)
                },
            ) { FileBadge(i) }
        }
        val icon = part(t, 0.50f, 0.64f)
        val move = part(t, 0.68f, 0.88f)
        Box(
            Modifier.size(150.dp)
                .graphicsLayer {
                    scaleX = 0.5f + 0.5f * icon
                    scaleY = 0.5f + 0.5f * icon
                    alpha = icon
                }
                .background(Brush.linearGradient(listOf(Color(0xFF6CC0FF), Color(0xFF1A52E0))), RoundedCornerShape(38.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // the upper arrow points right and the lower one left
            listOf(R.drawable.arrow_top to 1f, R.drawable.arrow_bottom to -1f).forEach { (art, way) ->
                Image(
                    painterResource(art), null,
                    Modifier.requiredSize(210.dp).graphicsLayer { translationX = way * 22f * move * density },
                )
            }
        }
        Text(
            "FluxShare",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.offset(y = 120.dp).graphicsLayer { alpha = part(clock.value, 0.62f, 0.78f) },
        )
    }
}
