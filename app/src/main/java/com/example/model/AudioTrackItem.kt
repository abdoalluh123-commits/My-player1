package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

enum class TrackSource {
    SYNTH,
    LOCAL,
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class SynthPreset {
    SYNTHWAVE,
    LOFI_RHODES,
    MELODIC_ARP,
    AMBIENT_DRONE,
    RETRO_GROOVE,
}

data class AudioTrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val source: TrackSource,
    val bpm: Int? = null,
    val musicalKey: String? = null,
    @DrawableRes val artworkResId: Int? = null,
    val localUri: String? = null,
    val synthPreset: SynthPreset? = null,
) {
    val isLocal: Boolean get() = source == TrackSource.LOCAL
}

object DefaultTracks {
    val synthTracks: List<AudioTrackItem> = listOf(
        AudioTrackItem(
            id = "synth_obsidian_pulse",
            title = "Obsidian Pulse",
            artist = "MY Studio Synth",
            durationMs = 72_000L,
            source = TrackSource.SYNTH,
            bpm = 96,
            musicalKey = "A min",
            artworkResId = R.drawable.img_art_ember,
            synthPreset = SynthPreset.SYNTHWAVE,
        ),
        AudioTrackItem(
            id = "synth_molten_glass",
            title = "Molten Glass",
            artist = "MY Studio Synth",
            durationMs = 78_000L,
            source = TrackSource.SYNTH,
            bpm = 78,
            musicalKey = "D min",
            artworkResId = R.drawable.img_art_nocturne,
            synthPreset = SynthPreset.LOFI_RHODES,
        ),
        AudioTrackItem(
            id = "synth_amber_horizon",
            title = "Amber Horizon",
            artist = "MY Studio Synth",
            durationMs = 68_000L,
            source = TrackSource.SYNTH,
            bpm = 114,
            musicalKey = "E min",
            artworkResId = R.drawable.img_art_solar,
            synthPreset = SynthPreset.MELODIC_ARP,
        ),
        AudioTrackItem(
            id = "synth_velvet_nocturne",
            title = "Velvet Nocturne",
            artist = "MY Studio Synth",
            durationMs = 84_000L,
            source = TrackSource.SYNTH,
            bpm = 68,
            musicalKey = "F min",
            artworkResId = R.drawable.img_art_horizon,
            synthPreset = SynthPreset.AMBIENT_DRONE,
        ),
        AudioTrackItem(
            id = "synth_copper_skyline",
            title = "Copper Skyline",
            artist = "MY Studio Synth",
            durationMs = 74_000L,
            source = TrackSource.SYNTH,
            bpm = 108,
            musicalKey = "C min",
            artworkResId = null,
            synthPreset = SynthPreset.RETRO_GROOVE,
        ),
    )
}
