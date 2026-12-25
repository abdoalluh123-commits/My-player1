package com.example.ui

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.LocalAudioPlayer
import com.example.audio.SynthEngine
import com.example.data.PlaylistPreferences
import com.example.model.AudioTrackItem
import com.example.model.DefaultTracks
import com.example.model.RepeatMode
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

data class MyPlayerUiState(
    val tracks: List<AudioTrackItem> = DefaultTracks.synthTracks,
    val currentTrackId: String = DefaultTracks.synthTracks.first().id,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = DefaultTracks.synthTracks.first().durationMs,
    val isSeeking: Boolean = false,
    val seekPreviewMs: Long = 0L,
    val isShuffleOn: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val spectrum: List<Float> = List(24) { 0f },
    val showOrderSavedBadge: Boolean = false,
    val snackbarMessage: String? = null,
    val isHydrated: Boolean = false,
) {
    val currentTrack: AudioTrackItem?
        get() = tracks.firstOrNull { it.id == currentTrackId } ?: tracks.firstOrNull()

    val displayedPositionMs: Long
        get() = if (isSeeking) seekPreviewMs else positionMs
}

class MyPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PlaylistPreferences(application.applicationContext)
    private val _uiState = MutableStateFlow(MyPlayerUiState())
    val uiState: StateFlow<MyPlayerUiState> = _uiState.asStateFlow()

    private var savedBadgeJob: kotlinx.coroutines.Job? = null
    private var activeSource: TrackSource? = null
    private var loadedTrackId: String? = null

    private val synthEngine = SynthEngine(
        onProgress = { posMs, bars ->
            _uiState.update { state ->
                if (activeSource == TrackSource.SYNTH) {
                    state.copy(
                        positionMs = if (state.isSeeking) state.positionMs else posMs,
                        spectrum = bars,
                    )
                } else {
                    state
                }
            }
        },
        onCompleted = {
            viewModelScope.launch { handleTrackCompleted() }
        },
        onError = { message ->
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    spectrum = List(24) { 0f },
                    snackbarMessage = message,
                )
            }
        },
    )

    private val localPlayer = LocalAudioPlayer(
        context = application.applicationContext,
        onProgress = { posMs, durMs, bars ->
            _uiState.update { state ->
                if (activeSource == TrackSource.LOCAL) {
                    state.copy(
                        positionMs = if (state.isSeeking) state.positionMs else posMs,
                        durationMs = durMs.coerceAtLeast(1_000L),
                        spectrum = bars,
                    )
                } else {
                    state
                }
            }
        },
        onCompleted = {
            viewModelScope.launch { handleTrackCompleted() }
        },
        onError = { message ->
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    spectrum = List(24) { 0f },
                    snackbarMessage = message,
                )
            }
        },
    )

    init {
        hydrateFromStorage()
    }

    private fun hydrateFromStorage() {
        viewModelScope.launch {
            val stored = runCatching { prefs.loadState() }.getOrNull()
            val mergedTracks = mergeTracks(
                synthDefaults = DefaultTracks.synthTracks,
                localTracks = stored?.localTracks.orEmpty(),
                savedOrderIds = stored?.orderedIds.orEmpty(),
            )
            val chosenTrack = mergedTracks.firstOrNull { it.id == stored?.lastTrackId }
                ?: mergedTracks.firstOrNull()

            _uiState.update {
                it.copy(
                    tracks = mergedTracks,
                    currentTrackId = chosenTrack?.id ?: "",
                    durationMs = chosenTrack?.durationMs ?: 0L,
                    positionMs = 0L,
                    isShuffleOn = stored?.isShuffleOn ?: false,
                    repeatMode = stored?.repeatMode ?: RepeatMode.ALL,
                    isHydrated = true,
                )
            }
        }
    }

    private fun mergeTracks(
        synthDefaults: List<AudioTrackItem>,
        localTracks: List<AudioTrackItem>,
        savedOrderIds: List<String>,
    ): List<AudioTrackItem> {
        val allById = (synthDefaults + localTracks).associateBy { it.id }
        val ordered = mutableListOf<AudioTrackItem>()
        val used = mutableSetOf<String>()

        savedOrderIds.forEach { id ->
            val track = allById[id]
            if (track != null && used.add(id)) {
                ordered.add(track)
            }
        }
        (synthDefaults + localTracks).forEach { track ->
            if (used.add(track.id)) {
                ordered.add(track)
            }
        }
        return ordered
    }

    fun selectTrack(trackId: String, autoPlay: Boolean = true) {
        val track = _uiState.value.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.id == loadedTrackId && activeSource == track.source) {
            if (autoPlay && !_uiState.value.isPlaying) {
                playCurrent()
            } else if (!autoPlay && _uiState.value.isPlaying) {
                pauseCurrent()
            }
            return
        }
        loadAndMaybePlay(track, autoPlay)
    }

    fun togglePlayPause() {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        if (state.isPlaying) {
            pauseCurrent()
        } else {
            if (loadedTrackId == track.id && activeSource == track.source) {
                playCurrent()
            } else {
                loadAndMaybePlay(track, autoPlay = true)
            }
        }
    }

    fun nextTrack(fromCompletion: Boolean = false) {
        val state = _uiState.value
        val list = state.tracks
        if (list.isEmpty()) return

        if (fromCompletion && state.repeatMode == RepeatMode.ONE) {
            state.currentTrack?.let { loadAndMaybePlay(it, autoPlay = true) }
            return
        }

        val currentIndex = list.indexOfFirst { it.id == state.currentTrackId }.coerceAtLeast(0)
        val nextIndex = when {
            state.isShuffleOn && list.size > 1 -> {
                val candidates = list.indices.filter { it != currentIndex }
                candidates[Random.nextInt(candidates.size)]
            }
            currentIndex < list.lastIndex -> currentIndex + 1
            state.repeatMode == RepeatMode.ALL || !fromCompletion -> 0
            else -> {
                pauseCurrent()
                return
            }
        }
        loadAndMaybePlay(list[nextIndex], autoPlay = true)
    }

    fun previousTrack() {
        val state = _uiState.value
        val list = state.tracks
        if (list.isEmpty()) return

        if (state.positionMs > 3_500L) {
            seekTo(0L)
            return
        }
        val currentIndex = list.indexOfFirst { it.id == state.currentTrackId }.coerceAtLeast(0)
        val prevIndex = if (currentIndex > 0) currentIndex - 1 else list.lastIndex
        loadAndMaybePlay(list[prevIndex], autoPlay = true)
    }

    fun onSeekStart(ms: Long) {
        _uiState.update {
            it.copy(
                isSeeking = true,
                seekPreviewMs = ms.coerceIn(0L, it.durationMs.coerceAtLeast(1L)),
            )
        }
    }

    fun onSeekChange(ms: Long) {
        _uiState.update {
            it.copy(seekPreviewMs = ms.coerceIn(0L, it.durationMs.coerceAtLeast(1L)))
        }
    }

    fun onSeekFinished() {
        val target = _uiState.value.seekPreviewMs
        _uiState.update {
            it.copy(
                isSeeking = false,
                positionMs = target,
            )
        }
        seekTo(target)
    }

    fun seekTo(ms: Long) {
        val state = _uiState.value
        val track = state.currentTrack ?: return
        val clamped = ms.coerceIn(0L, state.durationMs.coerceAtLeast(1L))
        if (loadedTrackId != track.id || activeSource != track.source) {
            // Preload paused at target position
            synthEngine.stop()
            localPlayer.stop()
            activeSource = track.source
            loadedTrackId = track.id
            if (track.source == TrackSource.SYNTH) {
                synthEngine.load(track, clamped)
            }
            _uiState.update { it.copy(positionMs = clamped) }
            return
        }
        when (activeSource) {
            TrackSource.SYNTH -> synthEngine.seekToMs(clamped)
            TrackSource.LOCAL -> localPlayer.seekToMs(clamped)
            null -> Unit
        }
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.isShuffleOn
        _uiState.update { it.copy(isShuffleOn = next) }
        viewModelScope.launch { runCatching { prefs.saveShuffle(next) } }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _uiState.update { it.copy(repeatMode = next) }
        viewModelScope.launch { runCatching { prefs.saveRepeatMode(next) } }
    }

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.tracks.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update state
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            state.copy(tracks = list)
        }
    }

    fun commitPlaylistOrder() {
        val currentOrder = _uiState.value.tracks.map { it.id }
        viewModelScope.launch {
            runCatching { prefs.saveOrder(currentOrder) }
            flashSavedBadge()
        }
    }

    fun moveTrackByAccessibility(trackId: String, delta: Int) {
        val currentList = _uiState.value.tracks
        val fromIdx = currentList.indexOfFirst { it.id == trackId }
        if (fromIdx == -1) return
        val toIdx = (fromIdx + delta).coerceIn(0, currentList.lastIndex)
        if (fromIdx != toIdx) {
            moveTrack(fromIdx, toIdx)
            commitPlaylistOrder()
        }
    }

    fun resetDefaultOrder() {
        val current = _uiState.value.tracks
        val locals = current.filter { it.isLocal }
        val reset = DefaultTracks.synthTracks + locals
        _uiState.update { it.copy(tracks = reset) }
        viewModelScope.launch {
            runCatching { prefs.savePlaylist(reset) }
            flashSavedBadge()
        }
    }

    fun importLocalAudio(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            // Persist read permission so imported audio works across app restarts
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val metadata = withContext(Dispatchers.IO) {
                extractAudioMetadata(app, uri)
            }

            val newTrack = AudioTrackItem(
                id = "local_${UUID.randomUUID()}",
                title = metadata.title,
                artist = metadata.artist,
                durationMs = metadata.durationMs,
                source = TrackSource.LOCAL,
                localUri = uri.toString(),
            )

            val updatedTracks = _uiState.value.tracks + newTrack
            _uiState.update {
                it.copy(
                    tracks = updatedTracks,
                    snackbarMessage = "Added ${newTrack.title} to playlist",
                )
            }
            runCatching { prefs.savePlaylist(updatedTracks) }
            flashSavedBadge()
            loadAndMaybePlay(newTrack, autoPlay = true)
        }
    }

    fun removeLocalTrack(trackId: String) {
        val state = _uiState.value
        val target = state.tracks.firstOrNull { it.id == trackId && it.isLocal } ?: return
        val updated = state.tracks.filterNot { it.id == trackId }
        val wasCurrent = state.currentTrackId == trackId

        if (wasCurrent) {
            synthEngine.stop()
            localPlayer.stop()
            activeSource = null
            loadedTrackId = null
        }

        val nextCurrent = if (wasCurrent) updated.firstOrNull() else state.currentTrack
        _uiState.update {
            it.copy(
                tracks = updated,
                currentTrackId = nextCurrent?.id.orEmpty(),
                durationMs = nextCurrent?.durationMs ?: 0L,
                positionMs = if (wasCurrent) 0L else it.positionMs,
                isPlaying = if (wasCurrent) false else it.isPlaying,
                spectrum = if (wasCurrent) List(24) { 0f } else it.spectrum,
                snackbarMessage = "Removed ${target.title}",
            )
        }

        viewModelScope.launch {
            runCatching { prefs.savePlaylist(updated) }
            flashSavedBadge()
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun loadAndMaybePlay(track: AudioTrackItem, autoPlay: Boolean) {
        synthEngine.stop()
        localPlayer.stop()
        activeSource = track.source
        loadedTrackId = track.id

        _uiState.update {
            it.copy(
                currentTrackId = track.id,
                positionMs = 0L,
                durationMs = track.durationMs,
                isPlaying = autoPlay,
                spectrum = List(24) { 0f },
            )
        }
        viewModelScope.launch { runCatching { prefs.saveLastTrackId(track.id) } }

        when (track.source) {
            TrackSource.SYNTH -> {
                synthEngine.load(track, 0L)
                if (autoPlay) synthEngine.play()
            }
            TrackSource.LOCAL -> {
                val uri = track.localUri
                if (uri.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            snackbarMessage = "Local audio file reference is missing",
                        )
                    }
                    return
                }
                localPlayer.load(
                    uriString = uri,
                    autoPlay = autoPlay,
                    onPrepared = { preparedDuration ->
                        _uiState.update { state ->
                            if (state.currentTrackId == track.id) {
                                state.copy(durationMs = preparedDuration)
                            } else {
                                state
                            }
                        }
                    },
                )
            }
        }
    }

    private fun playCurrent() {
        when (activeSource) {
            TrackSource.SYNTH -> synthEngine.play()
            TrackSource.LOCAL -> localPlayer.play()
            null -> return
        }
        _uiState.update { it.copy(isPlaying = true) }
    }

    private fun pauseCurrent() {
        when (activeSource) {
            TrackSource.SYNTH -> synthEngine.pause()
            TrackSource.LOCAL -> localPlayer.pause()
            null -> Unit
        }
        _uiState.update { it.copy(isPlaying = false, spectrum = List(24) { 0f }) }
    }

    private fun handleTrackCompleted() {
        nextTrack(fromCompletion = true)
    }

    private fun flashSavedBadge() {
        savedBadgeJob?.cancel()
        savedBadgeJob = viewModelScope.launch {
            _uiState.update { it.copy(showOrderSavedBadge = true) }
            delay(2_200L)
            _uiState.update { it.copy(showOrderSavedBadge = false) }
        }
    }

    private data class AudioMeta(
        val title: String,
        val artist: String,
        val durationMs: Long,
    )

    private fun extractAudioMetadata(app: Application, uri: Uri): AudioMeta {
        var displayName: String? = null
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx)
                    }
                }
        }

        val retriever = MediaMetadataRetriever()
        var title: String? = null
        var artist: String? = null
        var durationMs = 1_000L
        runCatching {
            retriever.setDataSource(app, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(1_000L) ?: 1_000L
        }
        runCatching { retriever.release() }

        val cleanFileName = displayName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        return AudioMeta(
            title = title?.trim()?.takeIf { it.isNotBlank() } ?: cleanFileName ?: "Imported Track",
            artist = artist?.trim()?.takeIf { it.isNotBlank() } ?: "Local Audio",
            durationMs = durationMs,
        )
    }

    override fun onCleared() {
        super.onCleared()
        synthEngine.release()
        localPlayer.release()
    }
}
