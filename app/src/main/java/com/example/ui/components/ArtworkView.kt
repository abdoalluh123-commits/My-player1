package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AudioTrackItem
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid

@Composable
fun TrackArtwork(
    track: AudioTrackItem,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    showActiveBorder: Boolean = false,
    isThumbnail: Boolean = false,
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (showActiveBorder) {
        AmberPrimary.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(ObsidianElevated)
            .border(width = 1.dp, color = borderColor, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            track.artworkResId != null -> {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(track.artworkResId)
                } else {
                    null
                }
                AsyncImage(
                    model = track.artworkResId,
                    contentDescription = stringResource(R.string.cd_album_art, track.title),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            track.isLocal -> {
                LocalAudioArtwork(isThumbnail = isThumbnail)
            }
            else -> {
                BrassVinylArtwork(
                    isPlaying = isPlaying && !isThumbnail,
                    isThumbnail = isThumbnail,
                )
            }
        }
    }
}

@Composable
private fun LocalAudioArtwork(isThumbnail: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF281C0E),
                        ObsidianBase,
                        Color(0xFF1A140E),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.36f
            drawCircle(
                color = AmberPrimary.copy(alpha = 0.16f),
                radius = radius,
                style = Stroke(width = 1.5f),
            )
            drawCircle(
                color = AmberDeep.copy(alpha = 0.25f),
                radius = radius * 0.72f,
                style = Stroke(width = 1f),
            )
        }
        Icon(
            imageVector = Icons.Rounded.AudioFile,
            contentDescription = null,
            tint = AmberBright.copy(alpha = 0.9f),
            modifier = if (isThumbnail) {
                Modifier.fillMaxSize(0.46f)
            } else {
                Modifier.fillMaxSize(0.38f)
            },
        )
    }
}

@Composable
private fun BrassVinylArtwork(
    isPlaying: Boolean,
    isThumbnail: Boolean,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vinyl_spin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vinyl_rotation",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF31200B),
                        ObsidianBase,
                        ObsidianVoid,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isPlaying) {
                        rotationZ = rotation
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.44f

            // Disc body
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF14110E),
                        Color(0xFF2B2117),
                        Color(0xFF0E0C0A),
                        Color(0xFF3B2810),
                        Color(0xFF14110E),
                    ),
                    center = center,
                ),
                radius = maxR,
                center = center,
            )

            // Concentric vinyl grooves
            val grooveCount = if (isThumbnail) 3 else 7
            for (i in 1..grooveCount) {
                val frac = 0.42f + (i.toFloat() / grooveCount.toFloat()) * 0.54f
                drawCircle(
                    color = if (i % 2 == 0) AmberPrimary.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f),
                    radius = maxR * frac,
                    center = center,
                    style = Stroke(width = if (isThumbnail) 1f else 1.2f),
                )
            }

            // Molten amber center label
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AmberBright, AmberPrimary, AmberDeep),
                    center = center,
                    radius = maxR * 0.34f,
                ),
                radius = maxR * 0.33f,
                center = center,
            )

            // Spindle hole
            drawCircle(
                color = ObsidianVoid,
                radius = maxR * 0.08f,
                center = center,
            )
        }
    }
}
