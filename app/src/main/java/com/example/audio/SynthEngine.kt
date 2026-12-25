package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.AudioTrackItem
import com.example.model.SynthPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Real-time stereo PCM synthesizer backed by Android [AudioTrack].
 *
 * Each [SynthPreset] renders a distinct multi-layered musical composition with
 * warm detuned pads, chord progressions, basslines, melodic arpeggios/leads,
 * soft percussion, stereo delay, one-pole low-pass warmth, and soft saturation.
 * Seeking updates the sample cursor directly for instant, accurate jumps.
 */
class SynthEngine(
    private val onProgress: (positionMs: Long, spectrum: List<Float>) -> Unit,
    private val onCompleted: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val sampleRate = 44_100
    private val channelCount = 2
    private val framesPerChunk = 1_024
    private val bandCount = 24
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var renderJob: Job? = null
    private var activeTrack: AudioTrackItem? = null
    private var activePreset: SynthPreset = SynthPreset.SYNTHWAVE
    private var totalFrames: Long = 0L

    private val currentFrame = AtomicLong(0L)
    private val isPlayingFlag = AtomicBoolean(false)
    private val seekRequested = AtomicBoolean(false)

    // Stereo feedback delay buffer (~0.32s)
    private val delayFrames = (sampleRate * 0.32).toInt()
    private val delayL = FloatArray(delayFrames)
    private val delayR = FloatArray(delayFrames)
    private var delayIdx = 0

    // Warm low-pass filter memory
    private var lpL = 0f
    private var lpR = 0f
    private var noiseSeed = 133791
    private val smoothedBands = FloatArray(bandCount)

    fun load(track: AudioTrackItem, startMs: Long = 0L) {
        stop()
        activeTrack = track
        activePreset = track.synthPreset ?: SynthPreset.SYNTHWAVE
        totalFrames = ((track.durationMs.coerceAtLeast(1_000L) * sampleRate) / 1000L)
        currentFrame.set(((startMs.coerceIn(0L, track.durationMs) * sampleRate) / 1000L))
        resetDspState()
    }

    fun play() {
        val track = activeTrack ?: return
        if (isPlayingFlag.get()) return
        if (currentFrame.get() >= totalFrames) {
            currentFrame.set(0L)
            resetDspState()
        }
        isPlayingFlag.set(true)
        startRenderLoop(track)
    }

    fun pause() {
        isPlayingFlag.set(false)
        renderJob?.cancel()
        renderJob = null
        smoothedBands.fill(0f)
        val posMs = (currentFrame.get() * 1000L) / sampleRate
        onProgress(posMs, List(bandCount) { 0f })
    }

    fun seekToMs(ms: Long) {
        val track = activeTrack ?: return
        val clampedMs = ms.coerceIn(0L, track.durationMs)
        currentFrame.set((clampedMs * sampleRate) / 1000L)
        seekRequested.set(true)
        resetDspState()
    }

    fun stop() {
        isPlayingFlag.set(false)
        renderJob?.cancel()
        renderJob = null
        currentFrame.set(0L)
        smoothedBands.fill(0f)
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun resetDspState() {
        delayL.fill(0f)
        delayR.fill(0f)
        delayIdx = 0
        lpL = 0f
        lpR = 0f
    }

    private fun startRenderLoop(track: AudioTrackItem) {
        renderJob?.cancel()
        renderJob = scope.launch {
            val minBufferBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(framesPerChunk * channelCount * 2 * 2)

            val audioTrack = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                isPlayingFlag.set(false)
                onError(e.message ?: "Unable to initialize audio output")
                return@launch
            }

            val pcmBuffer = ShortArray(framesPerChunk * channelCount)
            val bpm = (track.bpm ?: 96).toDouble()
            val preset = activePreset
            var lastUiReportFrame = -sampleRate.toLong()

            try {
                audioTrack.play()
                while (isActive && isPlayingFlag.get()) {
                    if (seekRequested.getAndSet(false)) {
                        audioTrack.flush()
                        lastUiReportFrame = -sampleRate.toLong()
                    }

                    val startFrame = currentFrame.get()
                    if (startFrame >= totalFrames) {
                        isPlayingFlag.set(false)
                        smoothedBands.fill(0f)
                        onProgress(track.durationMs, List(bandCount) { 0f })
                        onCompleted()
                        break
                    }

                    val framesToRender = minOf(framesPerChunk.toLong(), totalFrames - startFrame).toInt()
                    var energyLow = 0f
                    var energyMid = 0f
                    var energyHigh = 0f
                    var prevMono = 0f

                    for (i in 0 until framesToRender) {
                        val frame = startFrame + i
                        val t = frame.toDouble() / sampleRate.toDouble()
                        val pair = synthesizeFrame(preset, t, bpm)

                        // Smooth fade-in and fade-out at track boundaries
                        val fadeIn = (frame / (sampleRate * 1.4)).coerceIn(0.0, 1.0)
                        val remaining = (totalFrames - frame).coerceAtLeast(0L)
                        val fadeOut = (remaining / (sampleRate * 2.5)).coerceIn(0.0, 1.0)
                        val env = (fadeIn * fadeOut).toFloat()

                        // Stereo delay tail for lush studio depth
                        val wetMix = when (preset) {
                            SynthPreset.AMBIENT_DRONE -> 0.34f
                            SynthPreset.LOFI_RHODES -> 0.20f
                            SynthPreset.MELODIC_ARP -> 0.28f
                            SynthPreset.SYNTHWAVE -> 0.25f
                            SynthPreset.RETRO_GROOVE -> 0.18f
                        }
                        val fb = 0.38f
                        val dL = delayL[delayIdx]
                        val dR = delayR[delayIdx]
                        delayL[delayIdx] = pair.first + dR * fb
                        delayR[delayIdx] = pair.second + dL * fb
                        delayIdx = (delayIdx + 1) % delayFrames

                        // One-pole low-pass warmth
                        val cutoff = when (preset) {
                            SynthPreset.AMBIENT_DRONE -> 0.14f
                            SynthPreset.LOFI_RHODES -> 0.19f
                            SynthPreset.SYNTHWAVE -> 0.28f
                            SynthPreset.MELODIC_ARP -> 0.34f
                            SynthPreset.RETRO_GROOVE -> 0.32f
                        }
                        val mixL = pair.first + dL * wetMix
                        val mixR = pair.second + dR * wetMix
                        lpL += cutoff * (mixL - lpL)
                        lpR += cutoff * (mixR - lpR)

                        val outL = tanh((lpL * env * 1.15f).toDouble()).toFloat()
                        val outR = tanh((lpR * env * 1.15f).toDouble()).toFloat()

                        val mono = (outL + outR) * 0.5f
                        val diff = abs(mono - prevMono)
                        prevMono = mono
                        energyLow += lpL * lpL
                        energyMid += mono * mono
                        energyHigh += diff * diff

                        pcmBuffer[i * 2] = (outL.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                        pcmBuffer[i * 2 + 1] = (outR.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    }

                    val written = audioTrack.write(pcmBuffer, 0, framesToRender * channelCount)
                    if (written < 0) {
                        isPlayingFlag.set(false)
                        onError("Audio playback buffer error")
                        break
                    }

                    val newFrame = startFrame + framesToRender
                    currentFrame.set(newFrame)

                    // Update UI ~25 times per second
                    if (newFrame - lastUiReportFrame >= sampleRate / 25) {
                        lastUiReportFrame = newFrame
                        val tNow = newFrame.toDouble() / sampleRate.toDouble()
                        val lowRms = kotlin.math.sqrt((energyLow / framesToRender).toDouble()).toFloat()
                        val midRms = kotlin.math.sqrt((energyMid / framesToRender).toDouble()).toFloat()
                        val highRms = kotlin.math.sqrt((energyHigh / framesToRender).toDouble()).toFloat()

                        val bars = computeSpectrumBars(tNow, bpm, lowRms, midRms, highRms)
                        val posMs = (newFrame * 1000L) / sampleRate
                        onProgress(posMs, bars)
                    }
                }
            } finally {
                runCatching { audioTrack.pause() }
                runCatching { audioTrack.flush() }
                runCatching { audioTrack.release() }
            }
        }
    }

    private fun computeSpectrumBars(
        t: Double,
        bpm: Double,
        lowRms: Float,
        midRms: Float,
        highRms: Float,
    ): List<Float> {
        val beatPhase = (t * bpm / 60.0)
        for (i in 0 until bandCount) {
            val norm = i.toFloat() / (bandCount - 1).toFloat()
            val bandEnergy = when {
                norm < 0.30f -> lowRms * 2.2f
                norm < 0.70f -> midRms * 2.5f
                else -> highRms * 7.2f
            }
            val wave = (0.68f + 0.32f * sin(beatPhase * PI * (0.5 + norm * 1.4) + i * 0.65).toFloat())
            val arch = 1.0f - abs(norm - 0.42f) * 0.55f
            val target = (bandEnergy * wave * arch).coerceIn(0.06f, 1.0f)
            smoothedBands[i] = smoothedBands[i] * 0.52f + target * 0.48f
        }
        return smoothedBands.toList()
    }

    private fun synthesizeFrame(preset: SynthPreset, t: Double, bpm: Double): Pair<Float, Float> {
        val beatDur = 60.0 / bpm
        val barDur = beatDur * 4.0
        val beat = t / beatDur
        val beatFrac = beat - kotlin.math.floor(beat)
        val barIdx = (t / barDur).toInt()
        val step16 = (beat * 4.0).toInt()
        val stepFrac = (beat * 4.0) - kotlin.math.floor(beat * 4.0)

        return when (preset) {
            SynthPreset.SYNTHWAVE -> renderSynthwave(t, barIdx, beat, beatFrac, step16, stepFrac)
            SynthPreset.LOFI_RHODES -> renderLofiRhodes(t, barIdx, beat, beatFrac, step16, stepFrac)
            SynthPreset.MELODIC_ARP -> renderMelodicArp(t, barIdx, beat, beatFrac, step16, stepFrac)
            SynthPreset.AMBIENT_DRONE -> renderAmbientDrone(t, barIdx, beat, beatFrac)
            SynthPreset.RETRO_GROOVE -> renderRetroGroove(t, barIdx, beat, beatFrac, step16, stepFrac)
        }
    }

    // 1. Obsidian Pulse — Am, F, C, G (lush synthwave pad + punchy bass + shimmer arp + kick/hat)
    private fun renderSynthwave(
        t: Double,
        barIdx: Int,
        beat: Double,
        beatFrac: Double,
        step16: Int,
        stepFrac: Double,
    ): Pair<Float, Float> {
        val chords = arrayOf(
            intArrayOf(57, 60, 64, 67), // Am7
            intArrayOf(53, 57, 60, 64), // Fmaj7
            intArrayOf(48, 52, 55, 59), // Cmaj7
            intArrayOf(55, 59, 62, 67), // G6
        )
        val bassNotes = intArrayOf(33, 29, 36, 31)
        val chord = chords[barIdx % chords.size]
        val bassFreq = midiToFreq(bassNotes[barIdx % bassNotes.size])

        val sidechain = (1.0 - exp(-beatFrac * 8.0) * 0.52).toFloat()
        var padL = 0f
        var padR = 0f
        for (i in chord.indices) {
            val f = midiToFreq(chord[i])
            val detune = 1.0 + (i - 1.5) * 0.0028
            padL += softSaw(t * f) * 0.075f + sine(t * f * 0.5) * 0.03f
            padR += softSaw(t * f * detune) * 0.075f + sine(t * f * 0.501) * 0.03f
        }

        // Eighth-note pulsing synth bass
        val bassStepFrac = (beat * 2.0) - kotlin.math.floor(beat * 2.0)
        val bassEnv = exp(-bassStepFrac * 5.2).toFloat()
        val bass = (softSaw(t * bassFreq) * 0.19f + sine(t * bassFreq) * 0.21f) * bassEnv

        // Shimmering 16th arpeggio
        val arpPattern = intArrayOf(0, 1, 2, 3, 2, 1, 3, 2)
        val arpNote = chord[arpPattern[step16 % arpPattern.size]] + 12
        val arpEnv = exp(-stepFrac * 9.5).toFloat()
        val arpPan = if (step16 % 2 == 0) 0.7f else 0.3f
        val arp = (triangle(t * midiToFreq(arpNote)) * 0.11f + sine(t * midiToFreq(arpNote + 12)) * 0.04f) * arpEnv

        // Soft kick on every beat + crisp off-beat hat
        val kick = kickDrum(beatFrac) * 0.28f
        val hat = if (step16 % 4 == 2) hiHat(stepFrac) * 0.06f else 0f

        val l = padL * sidechain + bass + arp * arpPan + kick + hat
        val r = padR * sidechain + bass + arp * (1f - arpPan) + kick + hat
        return l to r
    }

    // 2. Molten Glass — Dm9, G13, Cmaj9, A7alt (warm electric piano chords + mellow lo-fi beat)
    private fun renderLofiRhodes(
        t: Double,
        barIdx: Int,
        beat: Double,
        beatFrac: Double,
        step16: Int,
        stepFrac: Double,
    ): Pair<Float, Float> {
        val chords = arrayOf(
            intArrayOf(50, 53, 57, 60, 64), // Dm9
            intArrayOf(55, 59, 62, 65, 69), // G9
            intArrayOf(48, 52, 55, 59, 62), // Cmaj9
            intArrayOf(45, 49, 55, 60),     // A7#9
        )
        val bassNotes = intArrayOf(38, 43, 36, 33)
        val chord = chords[barIdx % chords.size]
        val barBeat = beat % 4.0
        val chordEnv = (exp(-barBeat * 0.55) * (1.0 - exp(-barBeat * 28.0))).toFloat()

        // Gentle chorus tremolo
        val tremL = 0.85f + 0.15f * sin(t * 2.0 * PI * 3.1).toFloat()
        val tremR = 0.85f + 0.15f * sin(t * 2.0 * PI * 3.1 + 1.2).toFloat()

        var epL = 0f
        var epR = 0f
        for (i in chord.indices) {
            val f = midiToFreq(chord[i])
            val bell = sine(t * f * 2.0) * exp(-barBeat * 4.0).toFloat() * 0.04f
            val tone = sine(t * f) * 0.10f + sine(t * f * 3.0) * 0.015f + bell
            epL += tone * if (i % 2 == 0) 0.9f else 0.55f
            epR += tone * if (i % 2 == 0) 0.55f else 0.9f
        }

        // Warm sub bass
        val bassFreq = midiToFreq(bassNotes[barIdx % bassNotes.size])
        val bass = sine(t * bassFreq) * 0.24f * (0.7f + 0.3f * chordEnv)

        // Delicate top melody
        val melodyNotes = intArrayOf(74, 72, 69, 72, 76, 74, 67, 69)
        val melStep = (beat * 0.5).toInt()
        val melFrac = (beat * 0.5) - kotlin.math.floor(beat * 0.5)
        val melEnv = exp(-melFrac * 3.4).toFloat()
        val mel = sine(t * midiToFreq(melodyNotes[melStep % melodyNotes.size])) * melEnv * 0.09f

        // Subtle dusty kick + snare on 2 & 4
        val beatInBar = (beat.toInt()) % 4
        val kick = if (beatInBar == 0 || beatInBar == 2) kickDrum(beatFrac) * 0.20f else 0f
        val snare = if (beatInBar == 1 || beatInBar == 3) softSnare(beatFrac) * 0.085f else 0f
        val hat = if (step16 % 2 == 0) hiHat(stepFrac) * 0.028f else 0f
        val crackle = (whiteNoise() * 0.004f)

        val l = epL * chordEnv * tremL + bass + mel * 0.8f + kick + snare + hat + crackle
        val r = epR * chordEnv * tremR + bass + mel * 0.55f + kick + snare + hat + crackle
        return l to r
    }

    // 3. Amber Horizon — Em, C, G, D (bright hypnotic pluck arpeggio + sub pulse)
    private fun renderMelodicArp(
        t: Double,
        barIdx: Int,
        beat: Double,
        beatFrac: Double,
        step16: Int,
        stepFrac: Double,
    ): Pair<Float, Float> {
        val chords = arrayOf(
            intArrayOf(52, 55, 59, 64, 67), // Em
            intArrayOf(48, 52, 55, 60, 64), // C
            intArrayOf(55, 59, 62, 67, 71), // G
            intArrayOf(50, 54, 57, 62, 66), // D
        )
        val chord = chords[barIdx % chords.size]
        val bassFreq = midiToFreq(chord[0] - 12)
        val pattern = intArrayOf(0, 2, 1, 3, 4, 2, 3, 1, 0, 3, 2, 4, 3, 1, 2, 0)
        val noteMidi = chord[pattern[step16 % pattern.size]] + if (step16 % 8 == 7) 12 else 0
        val noteFreq = midiToFreq(noteMidi)
        val pluckEnv = exp(-stepFrac * 8.0).toFloat()
        val pluck = (softSaw(t * noteFreq) * 0.14f + triangle(t * noteFreq * 2.0) * 0.06f) * pluckEnv
        val pan = (0.5f + 0.35f * sin(step16 * 0.9).toFloat())

        // Evolving atmospheric pad
        val padL = (sine(t * midiToFreq(chord[0])) + sine(t * midiToFreq(chord[2]))) * 0.09f
        val padR = (sine(t * midiToFreq(chord[1])) + sine(t * midiToFreq(chord[3]))) * 0.09f
        val pump = (1.0 - exp(-beatFrac * 7.0) * 0.45).toFloat()

        val bass = (sine(t * bassFreq) * 0.22f + triangle(t * bassFreq * 2.0) * 0.06f) * pump
        val kick = kickDrum(beatFrac) * 0.24f
        val hat = if (step16 % 2 == 1) hiHat(stepFrac) * 0.055f else 0f

        return (pluck * pan + padL * pump + bass + kick + hat) to
            (pluck * (1f - pan) + padR * pump + bass + kick + hat)
    }

    // 4. Velvet Nocturne — Fm, Db, Ab, Eb (cinematic slow drone + resonant glass bells)
    private fun renderAmbientDrone(
        t: Double,
        barIdx: Int,
        beat: Double,
        beatFrac: Double,
    ): Pair<Float, Float> {
        val chords = arrayOf(
            intArrayOf(41, 48, 53, 56, 63), // Fm7
            intArrayOf(49, 53, 56, 60, 65), // Dbmaj7
            intArrayOf(44, 48, 51, 56, 63), // Abmaj7
            intArrayOf(51, 55, 58, 63, 67), // Eb
        )
        val chord = chords[barIdx % chords.size]
        val breath = (0.68 + 0.32 * sin(t * 2.0 * PI * 0.11)).toFloat()

        var droneL = 0f
        var droneR = 0f
        for (i in chord.indices) {
            val f = midiToFreq(chord[i])
            val wobble = 1.0 + 0.0022 * sin(t * 0.7 + i * 1.4)
            droneL += (sine(t * f) * 0.085f + triangle(t * f * 0.5) * 0.035f) * (if (i == 0) 1.3f else 0.9f)
            droneR += (sine(t * f * wobble) * 0.085f + triangle(t * f * 0.502) * 0.035f) * (if (i == 0) 1.3f else 0.9f)
        }

        // Sparse crystalline bell tones every 2 beats
        val bellIdx = (beat / 2.0).toInt()
        val bellFrac = (beat / 2.0) - kotlin.math.floor(beat / 2.0)
        val bellEnv = exp(-bellFrac * 2.2).toFloat() * (1.0 - exp(-bellFrac * 35.0)).toFloat()
        val bellNote = chord[bellIdx % chord.size] + 24
        val bellFreq = midiToFreq(bellNote)
        val bell = (sine(t * bellFreq) * 0.09f + sine(t * bellFreq * 2.0) * 0.025f) * bellEnv
        val pan = if (bellIdx % 2 == 0) 0.72f else 0.28f

        return (droneL * breath + bell * pan) to (droneR * breath + bell * (1f - pan))
    }

    // 5. Copper Skyline — Cm, Ab, Eb, Bb (funky retro groove with chord stabs & walking bass)
    private fun renderRetroGroove(
        t: Double,
        barIdx: Int,
        beat: Double,
        beatFrac: Double,
        step16: Int,
        stepFrac: Double,
    ): Pair<Float, Float> {
        val chords = arrayOf(
            intArrayOf(48, 51, 55, 58), // Cm7
            intArrayOf(56, 60, 63, 67), // Abmaj7
            intArrayOf(51, 55, 58, 62), // Ebmaj7
            intArrayOf(58, 62, 65, 70), // Bb
        )
        val bassRoots = intArrayOf(36, 32, 39, 34)
        val chord = chords[barIdx % chords.size]
        val root = bassRoots[barIdx % bassRoots.size]

        // Syncopated bass octave bounce
        val bassOctave = if (step16 % 4 == 2) 12 else 0
        val bassStep = if (step16 % 8 == 6) 7 else bassOctave
        val bassHit = step16 % 2 == 0
        val bassEnv = if (bassHit) exp(-stepFrac * 6.0).toFloat() else 0.2f
        val bassFreq = midiToFreq(root + bassStep)
        val bass = (softSaw(t * bassFreq) * 0.16f + sine(t * bassFreq) * 0.22f) * bassEnv

        // Brass-style warm chord stabs on off-beats
        val stabStep = step16 % 16
        val stabActive = stabStep == 0 || stabStep == 6 || stabStep == 10 || stabStep == 14
        val stabEnv = if (stabActive) exp(-stepFrac * 5.5).toFloat() else 0.08f
        var stabL = 0f
        var stabR = 0f
        for (i in chord.indices) {
            val f = midiToFreq(chord[i])
            stabL += softSaw(t * f) * 0.065f
            stabR += softSaw(t * f * 1.003) * 0.065f
        }

        // Crisp four-on-the-floor kick, snare on 2 & 4, open off-beat hats
        val beatInBar = beat.toInt() % 4
        val kick = kickDrum(beatFrac) * 0.28f
        val snare = if (beatInBar == 1 || beatInBar == 3) softSnare(beatFrac) * 0.12f else 0f
        val hat = if (step16 % 4 == 2) hiHat(stepFrac) * 0.075f else hiHat(stepFrac) * 0.02f

        return (bass + stabL * stabEnv + kick + snare + hat) to
            (bass + stabR * stabEnv + kick + snare + hat)
    }

    private fun kickDrum(beatFrac: Double): Float {
        val env = exp(-beatFrac * 14.0)
        val phase = 52.0 * beatFrac * 0.55 + 2.6 * (1.0 - exp(-beatFrac * 26.0))
        return (sin(2.0 * PI * phase) * env).toFloat()
    }

    private fun softSnare(beatFrac: Double): Float {
        val noiseEnv = exp(-beatFrac * 18.0).toFloat()
        val bodyEnv = exp(-beatFrac * 24.0).toFloat()
        return whiteNoise() * noiseEnv * 0.7f + sin(2.0 * PI * 185.0 * beatFrac).toFloat() * bodyEnv * 0.3f
    }

    private fun hiHat(stepFrac: Double): Float {
        return whiteNoise() * exp(-stepFrac * 26.0).toFloat()
    }

    private fun sine(phase: Double): Float = sin(2.0 * PI * phase).toFloat()

    private fun triangle(phase: Double): Float {
        val f = phase - kotlin.math.floor(phase)
        return (if (f < 0.5) 4.0 * f - 1.0 else 3.0 - 4.0 * f).toFloat()
    }

    private fun softSaw(phase: Double): Float {
        val f = phase - kotlin.math.floor(phase)
        val raw = (2.0 * f - 1.0)
        return (raw - raw * raw * raw * 0.18).toFloat()
    }

    private fun whiteNoise(): Float {
        noiseSeed = noiseSeed * 1103515245 + 12345
        return ((noiseSeed ushr 16) and 0x7FFF) / 16384.0f - 1.0f
    }

    private fun midiToFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)
}
