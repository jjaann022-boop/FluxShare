package com.fluxshare.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Rings spreading out from the logo with a sweeping beam, shown while searching. */
@Composable
fun Radar(size: Int) {
    val loop = rememberInfiniteTransition(label = "radar")
    val t by loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val color = MaterialTheme.colorScheme.primary
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size.dp)) {
            val radius = this.size.minDimension / 2
            repeat(3) { i ->
                val p = (t + i / 3f) % 1f
                drawCircle(color.copy(alpha = 0.28f * (1f - p)), radius * (0.25f + 0.75f * p))
            }
            for (k in 0 until 12) {
                drawArc(color.copy(alpha = 0.22f * (1f - k / 12f)), t * 360f - k * 6f, -6f, true)
            }
        }
        Logo(size / 3)
    }
}
