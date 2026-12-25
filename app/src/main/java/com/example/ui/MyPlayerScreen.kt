package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.DraggablePlaylist
import com.example.ui.components.NowPlayingDeck
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianHigh
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianVoid

@Composable
fun MyPlayerScreen(
    viewModel: MyPlayerViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android document picker for local audio files (MP3, WAV, M4A, FLAC, OGG)
    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalAudio(uri)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianHigh,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    actionColor = AmberBright,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF14100B),
                            ObsidianVoid,
                            Color(0xFF0A0806),
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            ) {
                // Minimal studio brand header
                BrandHeader(
                    isPlaying = state.isPlaying,
                    modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    val isWide = maxWidth >= 680.dp

                    if (isWide) {
                        // Two-pane tablet/landscape studio console layout
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            NowPlayingDeck(
                                track = state.currentTrack,
                                isPlaying = state.isPlaying,
                                positionMs = state.displayedPositionMs,
                                durationMs = state.durationMs,
                                isShuffleOn = state.isShuffleOn,
                                repeatMode = state.repeatMode,
                                spectrum = state.spectrum,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onPrevious = viewModel::previousTrack,
                                onNext = { viewModel.nextTrack(fromCompletion = false) },
                                onSeekStart = viewModel::onSeekStart,
                                onSeekChange = viewModel::onSeekChange,
                                onSeekFinished = viewModel::onSeekFinished,
                                onToggleShuffle = viewModel::toggleShuffle,
                                onCycleRepeat = viewModel::cycleRepeatMode,
                                expandedLayout = true,
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxHeight(),
                            )

                            DraggablePlaylist(
                                tracks = state.tracks,
                                currentTrackId = state.currentTrackId,
                                isPlaying = state.isPlaying,
                                showOrderSavedBadge = state.showOrderSavedBadge,
                                onSelectTrack = { id -> viewModel.selectTrack(id, autoPlay = true) },
                                onMoveTrack = viewModel::moveTrack,
                                onCommitOrder = viewModel::commitPlaylistOrder,
                                onMoveAccessibility = viewModel::moveTrackByAccessibility,
                                onImportAudioClick = {
                                    importAudioLauncher.launch(arrayOf("audio/*"))
                                },
                                onRemoveLocalTrack = viewModel::removeLocalTrack,
                                onResetOrder = viewModel::resetDefaultOrder,
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        // Balanced portrait layout showing both Now Playing Deck and Draggable Playlist
                        Column(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            NowPlayingDeck(
                                track = state.currentTrack,
                                isPlaying = state.isPlaying,
                                positionMs = state.displayedPositionMs,
                                durationMs = state.durationMs,
                                isShuffleOn = state.isShuffleOn,
                                repeatMode = state.repeatMode,
                                spectrum = state.spectrum,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onPrevious = viewModel::previousTrack,
                                onNext = { viewModel.nextTrack(fromCompletion = false) },
                                onSeekStart = viewModel::onSeekStart,
                                onSeekChange = viewModel::onSeekChange,
                                onSeekFinished = viewModel::onSeekFinished,
                                onToggleShuffle = viewModel::toggleShuffle,
                                onCycleRepeat = viewModel::cycleRepeatMode,
                                expandedLayout = false,
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            DraggablePlaylist(
                                tracks = state.tracks,
                                currentTrackId = state.currentTrackId,
                                isPlaying = state.isPlaying,
                                showOrderSavedBadge = state.showOrderSavedBadge,
                                onSelectTrack = { id -> viewModel.selectTrack(id, autoPlay = true) },
                                onMoveTrack = viewModel::moveTrack,
                                onCommitOrder = viewModel::commitPlaylistOrder,
                                onMoveAccessibility = viewModel::moveTrackByAccessibility,
                                onImportAudioClick = {
                                    importAudioLauncher.launch(arrayOf("audio/*"))
                                },
                                onRemoveLocalTrack = viewModel::removeLocalTrack,
                                onResetOrder = viewModel::resetDefaultOrder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandHeader(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("brand_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberContainer)
                    .border(
                        width = 1.dp,
                        color = if (isPlaying) AmberPrimary else AmberPrimary.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = AmberBright,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.brand_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberPrimary,
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBase)
                .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isPlaying) AmberBright else MaterialTheme.colorScheme.outline),
                )
                Text(
                    text = stringResource(if (isPlaying) R.string.status_live else R.string.status_ready),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPlaying) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
