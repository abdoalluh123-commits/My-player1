package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioTrackItem
import com.example.model.RepeatMode
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberDeep
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianHigh
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianVoid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingDeck(
    track: AudioTrackItem?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isShuffleOn: Boolean,
    repeatMode: RepeatMode,
    spectrum: List<Float>,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekStart: (Long) -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    expandedLayout: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1_000L)
    val safePosition = positionMs.coerceIn(0L, safeDuration)
    val glowAlpha = if (isPlaying) 0.28f else 0.12f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmberPrimary.copy(alpha = glowAlpha),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.22f, size.height * 0.22f),
                        radius = size.maxDimension * 0.72f,
                    ),
                    center = Offset(size.width * 0.22f, size.height * 0.22f),
                    radius = size.maxDimension * 0.72f,
                )
            },
        shape = RoundedCornerShape(24.dp),
        color = ObsidianBase.copy(alpha = 0.94f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isPlaying) AmberPrimary.copy(alpha = 0.36f) else ObsidianOutline.copy(alpha = 0.75f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = if (expandedLayout) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            if (expandedLayout) {
                // Spacious tablet/landscape studio hero card
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .aspectRatio(1f)
                        .shadow(
                            elevation = if (isPlaying) 24.dp else 10.dp,
                            shape = RoundedCornerShape(22.dp),
                            ambientColor = AmberPrimary,
                            spotColor = AmberPrimary,
                        ),
                ) {
                    if (track != null) {
                        TrackArtwork(
                            track = track,
                            isPlaying = isPlaying,
                            cornerRadius = 22.dp,
                            showActiveBorder = isPlaying,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                TrackInfoBlock(
                    track = track,
                    centered = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                // Compact portrait layout keeps both deck & draggable playlist visible together
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (track != null) {
                        TrackArtwork(
                            track = track,
                            isPlaying = isPlaying,
                            cornerRadius = 16.dp,
                            showActiveBorder = isPlaying,
                            modifier = Modifier
                                .size(92.dp)
                                .shadow(
                                    elevation = if (isPlaying) 18.dp else 6.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = AmberPrimary,
                                    spotColor = AmberPrimary,
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    TrackInfoBlock(
                        track = track,
                        centered = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real-time obsidian-and-amber waveform visualizer
            WaveformVisualizer(
                spectrum = spectrum,
                isPlaying = isPlaying,
                height = if (expandedLayout) 44.dp else 34.dp,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Seek bar with tabular timestamps
            Slider(
                value = safePosition.toFloat(),
                onValueChange = { newVal ->
                    onSeekStart(newVal.toLong())
                    onSeekChange(newVal.toLong())
                },
                onValueChangeFinished = onSeekFinished,
                valueRange = 0f..safeDuration.toFloat(),
                enabled = track != null,
                colors = SliderDefaults.colors(
                    thumbColor = AmberBright,
                    activeTrackColor = AmberPrimary,
                    inactiveTrackColor = ObsidianHigh,
                    disabledThumbColor = ObsidianOutline,
                    disabledActiveTrackColor = ObsidianOutline,
                    disabledInactiveTrackColor = ObsidianElevated,
                ),
                thumb = {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(AmberBright)
                            .border(2.dp, AmberContainer, CircleShape),
                    )
                },
                track = { sliderState ->
                    SliderDefaults.Track(
                        sliderState = sliderState,
                        modifier = Modifier.height(4.dp),
                        colors = SliderDefaults.colors(
                            activeTrackColor = AmberPrimary,
                            inactiveTrackColor = ObsidianHigh,
                        ),
                        thumbTrackGapSize = 2.dp,
                        drawStopIndicator = null,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seek_bar"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(safePosition),
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberBright,
                    modifier = Modifier.testTag("elapsed_time_text"),
                )
                Text(
                    text = formatDuration(safeDuration),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("total_time_text"),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Primary transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shuffleTint by animateColorAsState(
                    targetValue = if (isShuffleOn) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "shuffle_tint",
                )
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("shuffle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.action_shuffle),
                        tint = shuffleTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    enabled = track != null,
                    modifier = Modifier.testTag("previous_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.action_previous),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(30.dp),
                    )
                }

                // Molten amber primary Play / Pause control
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .shadow(
                            elevation = if (isPlaying) 20.dp else 10.dp,
                            shape = CircleShape,
                            ambientColor = AmberPrimary,
                            spotColor = AmberPrimary,
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(AmberBright, AmberPrimary, AmberDeep),
                            )
                        )
                        .clickable(
                            enabled = track != null,
                            role = Role.Button,
                            onClick = onTogglePlayPause,
                        )
                        .testTag("play_pause_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.action_pause else R.string.action_play
                        ),
                        tint = ObsidianVoid,
                        modifier = Modifier.size(34.dp),
                    )
                }

                IconButton(
                    onClick = onNext,
                    enabled = track != null,
                    modifier = Modifier.testTag("next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.action_next),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(30.dp),
                    )
                }

                val repeatActive = repeatMode != RepeatMode.OFF
                val repeatTint by animateColorAsState(
                    targetValue = if (repeatActive) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "repeat_tint",
                )
                val repeatDescription = when (repeatMode) {
                    RepeatMode.OFF -> stringResource(R.string.repeat_off)
                    RepeatMode.ALL -> stringResource(R.string.repeat_all)
                    RepeatMode.ONE -> stringResource(R.string.repeat_one)
                }
                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("repeat_button"),
                ) {
                    Icon(
                        imageVector = if (repeatMode == RepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = repeatDescription,
                        tint = repeatTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackInfoBlock(
    track: AudioTrackItem?,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            text = track?.title ?: stringResource(R.string.empty_playlist_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("now_playing_title"),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = track?.artist ?: stringResource(R.string.empty_playlist_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (track != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetadataPill(
                    text = stringResource(
                        if (track.isLocal) R.string.badge_local else R.string.badge_synth
                    ),
                    highlighted = true,
                )
                track.bpm?.let { bpm ->
                    MetadataPill(text = "$bpm BPM", highlighted = false)
                }
                track.musicalKey?.let { key ->
                    MetadataPill(text = key, highlighted = false)
                }
            }
        }
    }
}

@Composable
private fun MetadataPill(
    text: String,
    highlighted: Boolean,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) AmberContainer else ObsidianHigh)
            .border(
                width = 1.dp,
                color = if (highlighted) AmberPrimary.copy(alpha = 0.45f) else ObsidianOutline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
