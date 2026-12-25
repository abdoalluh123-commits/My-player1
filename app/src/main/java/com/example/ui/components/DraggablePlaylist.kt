package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.AudioTrackItem
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianHigh
import com.example.ui.theme.ObsidianOutline

@Composable
fun DraggablePlaylist(
    tracks: List<AudioTrackItem>,
    currentTrackId: String,
    isPlaying: Boolean,
    showOrderSavedBadge: Boolean,
    onSelectTrack: (String) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onCommitOrder: () -> Unit,
    onMoveAccessibility: (trackId: String, delta: Int) -> Unit,
    onImportAudioClick: () -> Unit,
    onRemoveLocalTrack: (String) -> Unit,
    onResetOrder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val latestTracks by rememberUpdatedState(tracks)

    var draggedTrackId by remember { mutableStateOf<String?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    Column(modifier = modifier.fillMaxSize()) {
        // Playlist header with track count, saved badge, reset, and Add Audio button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_playlist),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.tracks_count, tracks.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AnimatedVisibility(
                        visible = showOrderSavedBadge,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AmberContainer)
                                .border(1.dp, AmberPrimary.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("order_saved_badge"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = AmberBright,
                                modifier = Modifier.size(10.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.badge_saved),
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberBright,
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.playlist_drag_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onResetOrder,
                    modifier = Modifier.testTag("reset_order_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.action_reset_order),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Surface(
                    onClick = onImportAudioClick,
                    shape = RoundedCornerShape(10.dp),
                    color = AmberContainer,
                    border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("import_audio_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = AmberBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_import_audio),
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberBright,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (tracks.isEmpty()) {
            EmptyPlaylistCard(onResetOrder = onResetOrder)
        } else {
            val moveUpLabel = stringResource(R.string.action_move_up)
            val moveDownLabel = stringResource(R.string.action_move_down)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("playlist_list"),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = tracks,
                    key = { _, item -> item.id },
                ) { index, track ->
                    val isDragging = draggedTrackId == track.id
                    val isCurrent = track.id == currentTrackId
                    val scale by animateFloatAsState(
                        targetValue = if (isDragging) 1.025f else 1f,
                        animationSpec = spring(),
                        label = "row_scale",
                    )
                    val elevation by animateDpAsState(
                        targetValue = if (isDragging) 14.dp else 0.dp,
                        animationSpec = spring(),
                        label = "row_elevation",
                    )

                    val rowModifier = if (isDragging) {
                        Modifier
                            .zIndex(2f)
                            .graphicsLayer {
                                translationY = dragDeltaY
                                scaleX = scale
                                scaleY = scale
                                shadowElevation = elevation.toPx()
                            }
                    } else {
                        Modifier
                            .zIndex(0f)
                            .animateItem()
                    }

                    PlaylistRow(
                        index = index,
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        isDragging = isDragging,
                        onClick = { onSelectTrack(track.id) },
                        onRemove = if (track.isLocal) {
                            { onRemoveLocalTrack(track.id) }
                        } else {
                            null
                        },
                        handleDragModifier = Modifier.pointerInput(track.id) {
                            detectDragGestures(
                                onDragStart = {
                                    draggedTrackId = track.id
                                    dragDeltaY = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    draggedTrackId = null
                                    dragDeltaY = 0f
                                    onCommitOrder()
                                },
                                onDragCancel = {
                                    draggedTrackId = null
                                    dragDeltaY = 0f
                                    onCommitOrder()
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    if (draggedTrackId != track.id) return@detectDragGestures
                                    dragDeltaY += dragAmount.y

                                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                                    val draggedInfo = visibleItems.firstOrNull { it.key == track.id }
                                        ?: return@detectDragGestures
                                    val currentCenterY = draggedInfo.offset + dragDeltaY + draggedInfo.size / 2f

                                    val currentIdx = latestTracks.indexOfFirst { it.id == track.id }
                                    if (currentIdx == -1) return@detectDragGestures

                                    val targetInfo = visibleItems.firstOrNull { candidate ->
                                        if (candidate.key == track.id) return@firstOrNull false
                                        val top = candidate.offset.toFloat()
                                        val bottom = (candidate.offset + candidate.size).toFloat()
                                        currentCenterY in top..bottom
                                    }

                                    if (targetInfo != null) {
                                        val targetIdx = latestTracks.indexOfFirst { it.id == targetInfo.key }
                                        if (targetIdx != -1 && targetIdx != currentIdx) {
                                            val deltaOffset = targetInfo.offset - draggedInfo.offset
                                            onMoveTrack(currentIdx, targetIdx)
                                            dragDeltaY -= deltaOffset
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                            )
                        },
                        modifier = rowModifier
                            .semantics {
                                customActions = buildList {
                                    if (index > 0) {
                                        add(
                                            CustomAccessibilityAction(moveUpLabel) {
                                                onMoveAccessibility(track.id, -1)
                                                true
                                            }
                                        )
                                    }
                                    if (index < tracks.lastIndex) {
                                        add(
                                            CustomAccessibilityAction(moveDownLabel) {
                                                onMoveAccessibility(track.id, +1)
                                                true
                                            }
                                        )
                                    }
                                }
                            }
                            .testTag("playlist_row_${track.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    index: Int,
    track: AudioTrackItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
    handleDragModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val containerColor = when {
        isDragging -> ObsidianHigh
        isCurrent -> AmberContainer.copy(alpha = 0.55f)
        else -> ObsidianElevated.copy(alpha = 0.90f)
    }
    val borderColor = when {
        isDragging -> AmberBright
        isCurrent -> AmberPrimary.copy(alpha = 0.58f)
        else -> ObsidianOutline.copy(alpha = 0.52f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(width = if (isDragging) 1.5.dp else 1.dp, color = borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Track number or active amber equalizer bars
            Box(
                modifier = Modifier.width(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isPlaying) {
                    MiniPlayingBars(
                        modifier = Modifier.size(width = 14.dp, height = 14.dp),
                        color = AmberBright,
                    )
                } else {
                    Text(
                        text = formatTrackIndex(index),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isCurrent) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            TrackArtwork(
                track = track,
                isPlaying = isPlaying,
                cornerRadius = 9.dp,
                showActiveBorder = isCurrent,
                isThumbnail = true,
                modifier = Modifier.size(44.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) AmberBright else MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                    Text(
                        text = stringResource(
                            if (track.isLocal) R.string.badge_local else R.string.badge_synth
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.isLocal) AmberPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = if (isCurrent) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("remove_track_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_remove_track),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Dedicated small drag handle on the right side of every row (48dp touch target)
            val handleDescription = stringResource(R.string.cd_drag_handle, track.title)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(handleDragModifier)
                    .semantics { contentDescription = handleDescription }
                    .testTag("drag_handle_${track.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = null,
                    tint = if (isDragging) AmberBright else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyPlaylistCard(onResetOrder: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianBase,
        border = BorderStroke(1.dp, ObsidianOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = AmberPrimary,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.empty_playlist_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.empty_playlist_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                onClick = onResetOrder,
                shape = RoundedCornerShape(10.dp),
                color = AmberContainer,
                border = BorderStroke(1.dp, AmberPrimary.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = stringResource(R.string.action_reset_order),
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberBright,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
