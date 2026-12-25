package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Plays user-imported local audio files using Android [MediaPlayer] with
 * zero storage permissions required (uses persistable SAF content URIs).
 */
class LocalAudioPlayer(
    private val context: Context,
    private val onProgress: (positionMs: Long, durationMs: Long, spectrum: List<Float>) -> Unit,
    private val onCompleted: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var loadedUri: String? = null
    private val bandCount = 24
    private var tick = 0.0

    fun load(uriString: String, autoPlay: Boolean, onPrepared: (Long) -> Unit) {
        releasePlayer()
        loadedUri = uriString
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
        if (uri == null) {
            onError("Invalid local audio URI")
            return
        }

        val player = MediaPlayer()
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(context, uri)
            player.setOnPreparedListener { mp ->
                val dur = mp.duration.toLong().coerceAtLeast(1_000L)
                onPrepared(dur)
                if (autoPlay) {
                    mp.start()
                    startProgressPolling()
                }
            }
            player.setOnCompletionListener {
                stopProgressPolling()
                val dur = runCatching { it.duration.toLong() }.getOrDefault(0L)
                onProgress(dur, dur, List(bandCount) { 0f })
                onCompleted()
            }
            player.setOnErrorListener { _, _, _ ->
                stopProgressPolling()
                onError("Unable to play local audio file")
                true
            }
            mediaPlayer = player
            player.prepareAsync()
        } catch (e: Exception) {
            runCatching { player.release() }
            mediaPlayer = null
            onError(e.message ?: "Could not open local audio file")
        }
    }

    fun play() {
        val player = mediaPlayer ?: return
        runCatching {
            if (!player.isPlaying) {
                player.start()
                startProgressPolling()
            }
        }.onFailure {
            onError(it.message ?: "Playback error")
        }
    }

    fun pause() {
        stopProgressPolling()
        val player = mediaPlayer ?: return
        runCatching {
            if (player.isPlaying) {
                player.pause()
            }
            val pos = player.currentPosition.toLong().coerceAtLeast(0L)
            val dur = player.duration.toLong().coerceAtLeast(0L)
            onProgress(pos, dur, List(bandCount) { 0f })
        }
    }

    fun seekToMs(ms: Long) {
        val player = mediaPlayer ?: return
        runCatching {
            val dur = player.duration.toLong().coerceAtLeast(0L)
            player.seekTo(ms.coerceIn(0L, dur).toInt())
        }
    }

    fun stop() {
        stopProgressPolling()
        releasePlayer()
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun startProgressPolling() {
        stopProgressPolling()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { player.duration.toLong() }.getOrDefault(1_000L)
                tick += 0.16
                val bars = List(bandCount) { i ->
                    val norm = i.toFloat() / (bandCount - 1).toFloat()
                    val centerArch = 1.0f - abs(norm - 0.45f) * 0.65f
                    val wave = (
                        0.45f +
                            0.30f * sin(tick * 2.1 + i * 0.72).toFloat() +
                            0.20f * sin(tick * 3.7 - i * 1.15).toFloat()
                        )
                    (wave * centerArch).coerceIn(0.10f, 0.96f)
                }
                onProgress(pos, dur, bars)
                delay(40L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun releasePlayer() {
        loadedUri = null
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
    }
}
