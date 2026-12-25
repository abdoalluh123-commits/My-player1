package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianOutline

@Composable
fun WaveformVisualizer(
    spectrum: List<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
) {
    val safeBars = if (spectrum.isEmpty()) List(24) { 0f } else spectrum
    val animatedHeights = safeBars.mapIndexed { idx, value ->
        val resting = if (isPlaying) 0.14f else {
            val arch = 1f - kotlin.math.abs((idx.toFloat() / (safeBars.lastIndex.coerceAtLeast(1))) - 0.5f) * 1.4f
            (0.08f + arch.coerceAtLeast(0f) * 0.14f)
        }
        val target = if (isPlaying) value.coerceIn(0.10f, 1f) else resting
        animateFloatAsState(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "eq_bar_$idx",
        ).value
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val count = animatedHeights.size
        if (count == 0) return@Canvas
        val gap = size.width * 0.014f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        // Subtle baseline
        drawLine(
            color = ObsidianOutline.copy(alpha = 0.55f),
            start = Offset(0f, size.height - 1f),
            end = Offset(size.width, size.height - 1f),
            strokeWidth = 1f,
        )

        val activeBrush = Brush.verticalGradient(
            colors = listOf(AmberBright, AmberPrimary, AmberDeep),
            startY = 0f,
            endY = size.height,
        )
        val idleBrush = Brush.verticalGradient(
            colors = listOf(
                AmberPrimary.copy(alpha = 0.42f),
                AmberDeep.copy(alpha = 0.20f),
            ),
            startY = size.height * 0.5f,
            endY = size.height,
        )

        animatedHeights.forEachIndexed { index, frac ->
            val barH = (size.height * frac).coerceAtLeast(3f)
            val x = index * (barWidth + gap)
            val y = size.height - barH

            if (isPlaying && frac > 0.55f) {
                drawRoundRect(
                    color = AmberPrimary.copy(alpha = 0.22f),
                    topLeft = Offset(x - 1.5f, y - 2f),
                    size = Size(barWidth + 3f, barH + 2f),
                    cornerRadius = radius,
                )
            }

            drawRoundRect(
                brush = if (isPlaying) activeBrush else idleBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
fun MiniPlayingBars(
    modifier: Modifier = Modifier,
    color: Color = AmberPrimary,
) {
    val heights = listOf(0.55f, 0.95f, 0.68f)
    Canvas(modifier = modifier) {
        val gap = size.width * 0.16f
        val barWidth = (size.width - gap * 2f) / 3f
        heights.forEachIndexed { index, frac ->
            val h = size.height * frac
            val x = index * (barWidth + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
